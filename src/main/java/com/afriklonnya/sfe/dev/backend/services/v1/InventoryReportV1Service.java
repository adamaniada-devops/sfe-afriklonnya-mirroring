package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.entities.Item;
import com.afriklonnya.sfe.dev.backend.entities.StockMovement;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.enums.StockMovementType;
import com.afriklonnya.sfe.dev.backend.repositories.ItemRepository;
import com.afriklonnya.sfe.dev.backend.repositories.StockMovementRepository;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

/**
 * Rapport d'inventaire indépendant (spec SFE §2.20) : état des stocks à l'ouverture et à la clôture
 * d'une période, séparé du rapport A (spec §5).
 *
 * <p>Le stock d'une date est reconstitué à partir du stock actuel et des mouvements postérieurs :
 * {@code stock(t) = stock actuel − Σ quantités des mouvements après t}. Aucun stock initial n'est donc supposé.
 * Les quantités signées des mouvements sont : positif = entrée, négatif = sortie.</p>
 */
@Service
@RequiredArgsConstructor
public class InventoryReportV1Service {

    private final ItemRepository itemRepository;
    private final StockMovementRepository stockMovementRepository;
    private final ElectronicJournalV1Service journalService;

    public record InventoryLine(String itemCode, String designation, String unitOfMeasure,
                                BigDecimal unitPriceHT, BigDecimal openingStock, BigDecimal entries,
                                BigDecimal exits, BigDecimal adjustments, BigDecimal closingStock,
                                BigDecimal closingValueHT, boolean negativeStock) {}

    public record InventoryReport(UUID taxpayerId, Instant from, Instant to, Instant generatedAt,
                                  List<InventoryLine> lines, BigDecimal totalClosingValueHT,
                                  long negativeStockCount) {}

    @Transactional
    public InventoryReport generate(UUID taxpayerId, Instant from, Instant to) {
        Objects.requireNonNull(from, "La date de début est obligatoire.");
        Objects.requireNonNull(to, "La date de fin est obligatoire.");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("La date de début doit précéder la date de fin.");
        }
        Instant now = Instant.now();
        if (to.isAfter(now)) {
            throw new IllegalArgumentException("La date de fin ne peut pas être dans le futur.");
        }

        Map<UUID, List<StockMovement>> movementsByItem = new HashMap<>();
        for (StockMovement m : stockMovementRepository.findByItemTaxpayerIdOrderByCreatedAtAsc(taxpayerId)) {
            movementsByItem.computeIfAbsent(m.getItem().getId(), k -> new ArrayList<>()).add(m);
        }

        List<InventoryLine> lines = new ArrayList<>();
        BigDecimal totalValue = BigDecimal.ZERO;
        long negatives = 0;

        for (Item item : itemRepository.findByTaxpayerId(taxpayerId)) {
            if (item.getItemType() == ItemType.LOCSER || item.getItemType() == ItemType.IMPSERV) {
                continue; // les services ne gèrent pas de stock
            }
            BigDecimal stockNow = item.getStockQuantity() != null ? item.getStockQuantity() : BigDecimal.ZERO;
            List<StockMovement> movements = movementsByItem.getOrDefault(item.getId(), List.of());

            BigDecimal afterFrom = sumQuantities(movements, m -> m.getCreatedAt().isAfter(from));
            BigDecimal afterTo = sumQuantities(movements, m -> m.getCreatedAt().isAfter(to));
            BigDecimal opening = stockNow.subtract(afterFrom);
            BigDecimal closing = stockNow.subtract(afterTo);

            BigDecimal entries = sumQuantities(movements, m -> inPeriod(m, from, to)
                    && m.getMovementType() != StockMovementType.ADJUST && m.getQuantity().signum() > 0);
            BigDecimal exits = sumQuantities(movements, m -> inPeriod(m, from, to)
                    && m.getMovementType() != StockMovementType.ADJUST && m.getQuantity().signum() < 0);
            BigDecimal adjustments = sumQuantities(movements, m -> inPeriod(m, from, to)
                    && m.getMovementType() == StockMovementType.ADJUST);

            BigDecimal price = item.getUnitPriceHT() != null ? item.getUnitPriceHT() : BigDecimal.ZERO;
            BigDecimal value = closing.multiply(price).setScale(2, RoundingMode.HALF_UP);
            boolean negative = closing.signum() < 0;
            if (negative) {
                negatives++;
            }
            totalValue = totalValue.add(value);

            lines.add(new InventoryLine(item.getItemCode(), item.getDesignation(), item.getUnitOfMeasure(),
                    price, opening, entries, exits, adjustments, closing, value, negative));
        }

        lines.sort(Comparator.comparing(InventoryLine::itemCode, Comparator.nullsLast(Comparator.naturalOrder())));
        InventoryReport report = new InventoryReport(taxpayerId, from, to, now, lines, totalValue, negatives);

        UUID currentUser = UserUtils.getCurrentUserId();
        journalService.logEvent(ElectronicJournalDTO.EventContext.builder()
                .userId(currentUser != null ? currentUser.toString() : "system")
                .eventType("INVENTORY_REPORT")
                .entityType("TAXPAYER")
                .entityId(taxpayerId)
                .snapshot("inventaire " + from + " → " + to + " : " + lines.size() + " article(s), "
                        + negatives + " stock(s) négatif(s), valeur " + totalValue.toPlainString())
                .additionalInfo("Rapport d'inventaire (spec §2.20)")
                .build());
        return report;
    }

    private static boolean inPeriod(StockMovement m, Instant from, Instant to) {
        Instant t = m.getCreatedAt();
        return t != null && t.isAfter(from) && !t.isAfter(to);
    }

    private static BigDecimal sumQuantities(List<StockMovement> movements, java.util.function.Predicate<StockMovement> filter) {
        BigDecimal sum = BigDecimal.ZERO;
        for (StockMovement m : movements) {
            if (m.getCreatedAt() != null && m.getQuantity() != null && filter.test(m)) {
                sum = sum.add(m.getQuantity());
            }
        }
        return sum;
    }
}
