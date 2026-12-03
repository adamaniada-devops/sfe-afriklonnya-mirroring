package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.InvoiceLineDTO.*;
import com.afriklonnya.sfe.dev.backend.dtos.ItemDTO.ItemResponseDTO;
import com.afriklonnya.sfe.dev.backend.entities.Invoice;
import com.afriklonnya.sfe.dev.backend.entities.InvoiceLine;
import com.afriklonnya.sfe.dev.backend.entities.Item;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.enums.PriceMode;
import com.afriklonnya.sfe.dev.backend.repositories.InvoiceLineRepository;
import com.afriklonnya.sfe.dev.backend.repositories.InvoiceRepository;
import com.afriklonnya.sfe.dev.backend.repositories.ItemRepository;
import com.afriklonnya.sfe.dev.backend.services.InvoiceCalculationService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceLineV1Service {

    private static final String INVOICE_LINE_NOT_FOUND_MESSAGE = "InvoiceLine not found with id: ";
    private static final String INVOICE_NOT_FOUND_MESSAGE = "Invoice not found with id: ";

    private final InvoiceLineRepository invoiceLineRepository;
    private final InvoiceRepository invoiceRepository;
    private final ItemRepository itemRepository;
    private final ModelMapper modelMapper;
    private final InvoiceCalculationService calculationService;
    private final StockMovementV1Service stockMovementService;
    private final InvoiceApprovalService approvalService;

    // =============== MÉTHODE UTILITAIRE ===============

    /**
     * Vérifie si l'article est un bien physique (impacte le stock).
     * Les services (LOCSER, IMPSERV) n'affectent pas le stock.
     */
    private boolean isPhysicalGood(Item item) {
        if (item == null) return false;
        ItemType type = item.getItemType();
        return type == ItemType.LOCBIE || type == ItemType.IMPBIE;
    }

    // =============== CREATE ===============

    @Transactional
    /**
     * Refuse toute modification de ligne sur une facture certifiée, synchronisée ou annulée.
     *
     * @throws IllegalStateException si la facture n'est plus modifiable
     */
    private void assertInvoiceEditable(Invoice invoice) {
        if (invoice.getCertifiedBy() != null
                || invoice.getStatus() == InvoiceStatus.CERTIFIED
                || invoice.getStatus() == InvoiceStatus.SYNCHRONIZED
                || invoice.getStatus() == InvoiceStatus.CANCELLED) {
            throw new IllegalStateException("La facture " + invoice.getInvoiceNumber()
                    + " est certifiée : ses lignes ne peuvent plus être modifiées.");
        }
    }

    public InvoiceLineResponseDTO createInvoiceLine(InvoiceLineCreateDTO createDTO) {
        Invoice invoice = invoiceRepository.findById(createDTO.getInvoiceId())
                .orElseThrow(() -> new EntityNotFoundException(INVOICE_NOT_FOUND_MESSAGE + createDTO.getInvoiceId()));
        assertInvoiceEditable(invoice);

        InvoiceLine line = Objects.requireNonNull(
                modelMapper.map(createDTO, InvoiceLine.class),
                "Failed to map InvoiceLineCreateDTO to InvoiceLine entity"
        );
        line.setInvoice(invoice);

        // 1. Récupération de l'article (si fourni)
        Item item = null;
        if (createDTO.getItemId() != null) {
            item = itemRepository.findById(createDTO.getItemId())
                    .orElseThrow(() -> new EntityNotFoundException("Item not found with id: " + createDTO.getItemId()));
            line.setItem(item);
            if (createDTO.getItemCode() == null) line.setItemCode(item.getItemCode());
            if (createDTO.getItemDesignation() == null) line.setItemDesignation(item.getDesignation());
            if (createDTO.getItemType() == null) line.setItemType(item.getItemType());
            if (createDTO.getVatRate() == null && item.getDefaultTaxGroup() != null) {
                line.setVatRate(item.getDefaultTaxGroup().getVatRate());
            }
            if (createDTO.getSpecificTax() == null && item.getDefaultSpecificTax() != null) {
                line.setSpecificTax(item.getDefaultSpecificTax());
            }
        }

        // 2. Initialisation des valeurs par défaut
        if (line.getDiscountAmount() == null) line.setDiscountAmount(BigDecimal.ZERO);
        if (line.getSpecificTax() == null) line.setSpecificTax(BigDecimal.ZERO);
        if (line.getVatRate() == null) line.setVatRate(BigDecimal.ZERO);
        if (line.getQuantity() == null || line.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("La quantité doit être strictement positive.");
        }
        if (line.getUnitPriceHT() == null || line.getUnitPriceHT().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("Le prix unitaire ne peut pas être négatif.");
        }

        // 3. VÉRIFICATION DU STOCK (pour les biens physiques)
        if (isPhysicalGood(line.getItem())) {
            BigDecimal available = line.getItem().getStockQuantity() != null ?
                    line.getItem().getStockQuantity() : BigDecimal.ZERO;
            if (available.compareTo(line.getQuantity()) < 0) {
                throw new IllegalStateException(
                        String.format("Stock insuffisant pour l'article '%s' (Code: %s). " +
                                        "Disponible : %s, Demandé : %s",
                                line.getItem().getDesignation(),
                                line.getItem().getItemCode(),
                                available, line.getQuantity())
                );
            }
        }

        // 4. Calcul des montants de la ligne
        computeLineAmounts(line, invoice.getPriceMode());

        // 5. Sauvegarde de la ligne
        line = invoiceLineRepository.save(line);

        // 6. DÉCRÉMENTATION DU STOCK (après sauvegarde)
        if (isPhysicalGood(line.getItem())) {
            stockMovementService.removeStock(
                    line.getItem().getId(),
                    line.getQuantity(),
                    invoice.getInvoiceNumber()
            );
            log.debug("Stock retiré pour l'article {} : {} unités", line.getItem().getItemCode(), line.getQuantity());
        }

        // 7. Recalcul des totaux de la facture (une modification annule une validation existante)
        approvalService.resetValidationIfValidated(invoice);
        Invoice recalculatedInvoice = calculationService.calculateInvoice(invoice);
        invoiceRepository.save(recalculatedInvoice);

        return mapToResponseDTO(line);
    }

    // =============== READ ===============

    @Transactional(readOnly = true)
    public Page<InvoiceLineResponseDTO> getAllInvoiceLines(Specification<InvoiceLine> spec, Pageable pageable) {
        Specification<InvoiceLine> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return invoiceLineRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public InvoiceLineResponseDTO getInvoiceLineById(UUID id) {
        InvoiceLine line = invoiceLineRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(INVOICE_LINE_NOT_FOUND_MESSAGE + id));
        return mapToResponseDTO(line);
    }

    // =============== UPDATE ===============

    @Transactional
    public InvoiceLineResponseDTO updateInvoiceLine(InvoiceLineUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "InvoiceLineUpdateDTO cannot be null");
        UUID lineId = Objects.requireNonNull(updateDTO.getId(), "InvoiceLine ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        InvoiceLine existing = invoiceLineRepository.findById(lineId)
                .orElseThrow(() -> new EntityNotFoundException(INVOICE_LINE_NOT_FOUND_MESSAGE + lineId));

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "InvoiceLine with id " + lineId + " has been modified by another transaction. " +
                            "Current version: " + existing.getVersion() + ", sent version: " + version
            );
        }

        // ----- Mémorisation de l'état avant modification -----
        Item oldItem = existing.getItem();
        BigDecimal oldQuantity = existing.getQuantity();
        Invoice invoice = existing.getInvoice();
        assertInvoiceEditable(invoice);

        boolean hasChanges = false;

        // ----- Changement de facture (rare) -----
        if (updateDTO.getInvoiceId() != null && !updateDTO.getInvoiceId().equals(existing.getInvoice().getId())) {
            invoice = invoiceRepository.findById(updateDTO.getInvoiceId())
                    .orElseThrow(() -> new EntityNotFoundException(INVOICE_NOT_FOUND_MESSAGE + updateDTO.getInvoiceId()));
            existing.setInvoice(invoice);
            hasChanges = true;
        }

        // ----- Mise à jour des champs simples -----
        if (updateDTO.getLineNumber() != null) {
            existing.setLineNumber(updateDTO.getLineNumber());
            hasChanges = true;
        }
        if (updateDTO.getItemCode() != null) {
            existing.setItemCode(updateDTO.getItemCode());
            hasChanges = true;
        }
        if (updateDTO.getItemDesignation() != null) {
            existing.setItemDesignation(updateDTO.getItemDesignation());
            hasChanges = true;
        }
        if (updateDTO.getItemType() != null) {
            existing.setItemType(updateDTO.getItemType());
            hasChanges = true;
        }
        if (updateDTO.getQuantity() != null) {
            existing.setQuantity(updateDTO.getQuantity());
            hasChanges = true;
        }
        if (updateDTO.getUnitPriceHT() != null) {
            existing.setUnitPriceHT(updateDTO.getUnitPriceHT());
            hasChanges = true;
        }
        if (updateDTO.getDiscountAmount() != null) {
            existing.setDiscountAmount(updateDTO.getDiscountAmount());
            hasChanges = true;
        }
        if (updateDTO.getVatRate() != null) {
            existing.setVatRate(updateDTO.getVatRate());
            hasChanges = true;
        }
        if (updateDTO.getSpecificTax() != null) {
            existing.setSpecificTax(updateDTO.getSpecificTax());
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        // ----- Changement d'article (itemId) -----
        Item newItem = null;
        if (updateDTO.getItemId() != null) {
            newItem = itemRepository.findById(updateDTO.getItemId())
                    .orElseThrow(() -> new EntityNotFoundException("Item not found with id: " + updateDTO.getItemId()));
            existing.setItem(newItem);
            hasChanges = true;
        }

        // ----- Si des modifications ont eu lieu, on gère le stock et on recalcule -----
        if (hasChanges) {
            // 1. Gestion du stock (uniquement si un article physique est impliqué)
            boolean oldIsPhysical = isPhysicalGood(oldItem);
            boolean newIsPhysical = isPhysicalGood(newItem != null ? newItem : oldItem);

            if (oldIsPhysical || newIsPhysical) {
                // Cas 1 : l'article a changé
                if (newItem != null && !newItem.equals(oldItem)) {
                    // Remettre le stock de l'ancien article
                    if (oldIsPhysical) {
                        stockMovementService.addStock(
                                oldItem.getId(),
                                oldQuantity,
                                invoice.getInvoiceNumber(),
                                "Changement d'article sur la ligne de facture (ancien article)"
                        );
                        log.debug("Stock remis pour l'ancien article {} : {} unités", oldItem.getItemCode(), oldQuantity);
                    }
                    // Retirer du nouveau article (si physique)
                    if (newIsPhysical) {
                        // Vérifier la disponibilité du stock du nouvel article
                        BigDecimal newAvailable = newItem.getStockQuantity() != null ?
                                newItem.getStockQuantity() : BigDecimal.ZERO;
                        if (newAvailable.compareTo(existing.getQuantity()) < 0) {
                            throw new IllegalStateException(
                                    String.format("Stock insuffisant pour le nouvel article '%s' (Code: %s). " +
                                                    "Disponible : %s, Demandé : %s",
                                            newItem.getDesignation(),
                                            newItem.getItemCode(),
                                            newAvailable, existing.getQuantity())
                            );
                        }
                        stockMovementService.removeStock(
                                newItem.getId(),
                                existing.getQuantity(),
                                invoice.getInvoiceNumber()
                        );
                        log.debug("Stock retiré pour le nouvel article {} : {} unités", newItem.getItemCode(), existing.getQuantity());
                    }
                }
                // Cas 2 : le même article, mais la quantité a changé
                else if (oldIsPhysical && updateDTO.getQuantity() != null) {
                    BigDecimal delta = existing.getQuantity().subtract(oldQuantity);
                    if (delta.compareTo(BigDecimal.ZERO) > 0) {
                        // On vend plus → retirer la différence
                        stockMovementService.removeStock(oldItem.getId(), delta, invoice.getInvoiceNumber());
                        log.debug("Stock retiré pour l'article {} (quantité augmentée) : {} unités", oldItem.getItemCode(), delta);
                    } else if (delta.compareTo(BigDecimal.ZERO) < 0) {
                        // On vend moins → remettre la différence
                        stockMovementService.addStock(oldItem.getId(), delta.abs(), invoice.getInvoiceNumber(),
                                "Réduction de quantité sur facture");
                        log.debug("Stock remis pour l'article {} (quantité réduite) : {} unités", oldItem.getItemCode(), delta.abs());
                    }
                }
            }

            // 2. Recalcul des montants de la ligne
            computeLineAmounts(existing, invoice.getPriceMode());

            // 3. Sauvegarde de la ligne
            existing = invoiceLineRepository.save(existing);

            // 4. Recalcul des totaux de la facture (une modification annule une validation existante)
            approvalService.resetValidationIfValidated(invoice);
            Invoice recalculatedInvoice = calculationService.calculateInvoice(invoice);
            invoiceRepository.save(recalculatedInvoice);
        }

        return mapToResponseDTO(existing);
    }

    // =============== DELETE (une seule ligne) ===============

    @Transactional
    public void deleteInvoiceLine(UUID id) {
        InvoiceLine line = invoiceLineRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(INVOICE_LINE_NOT_FOUND_MESSAGE + id));

        Invoice invoice = line.getInvoice();

        // 1. Remettre le stock AVANT la suppression (soft delete)
        if (isPhysicalGood(line.getItem()) && Boolean.FALSE.equals(line.getDeleted())) {
            stockMovementService.addStock(
                    line.getItem().getId(),
                    line.getQuantity(),
                    invoice.getInvoiceNumber(),
                    "Annulation de la ligne de facture"
            );
            log.debug("Stock remis pour l'article {} : {} unités (suppression ligne)",
                    line.getItem().getItemCode(), line.getQuantity());
        }

        // 2. Suppression logique
        line.setDeleted(true);
        invoiceLineRepository.save(line);

        // 3. Recalcul des totaux de la facture
        if (invoice != null && !invoice.getDeleted()) {
            approvalService.resetValidationIfValidated(invoice);
            Invoice recalculatedInvoice = calculationService.calculateInvoice(invoice);
            invoiceRepository.save(recalculatedInvoice);
        }
    }

    // =============== DELETE (en masse) ===============

    @Transactional
    public void deleteInvoiceLinesInBulk(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) return;

        List<InvoiceLine> lines = invoiceLineRepository.findAllById(ids);

        // 1. Remettre le stock pour chaque ligne (si physique et non déjà supprimée)
        for (InvoiceLine line : lines) {
            if (isPhysicalGood(line.getItem()) && Boolean.FALSE.equals(line.getDeleted())) {
                stockMovementService.addStock(
                        line.getItem().getId(),
                        line.getQuantity(),
                        line.getInvoice().getInvoiceNumber(),
                        "Suppression en masse de lignes de facture"
                );
                log.debug("Stock remis pour l'article {} : {} unités (suppression en masse)",
                        line.getItem().getItemCode(), line.getQuantity());
            }
        }

        // 2. Suppression logique en masse
        invoiceLineRepository.softDeleteAllById(ids);

        // 3. Recalcul des totaux pour toutes les factures concernées
        lines.stream()
                .map(InvoiceLine::getInvoice)
                .distinct()
                .filter(inv -> !inv.getDeleted())
                .forEach(inv -> {
                    approvalService.resetValidationIfValidated(inv);
                    Invoice recalculated = calculationService.calculateInvoice(inv);
                    invoiceRepository.save(recalculated);
                });
    }

    // =============== MÉTHODES PRIVÉES ===============

    private void computeLineAmounts(InvoiceLine line, PriceMode priceMode) {
        if (priceMode == null) {
            priceMode = PriceMode.HT;
        }

        BigDecimal qty = line.getQuantity().setScale(4, RoundingMode.HALF_UP);
        BigDecimal unitPrice = line.getUnitPriceHT().setScale(2, RoundingMode.HALF_UP);
        BigDecimal vatRate = line.getVatRate().setScale(2, RoundingMode.HALF_UP);
        BigDecimal discount = line.getDiscountAmount() != null ? line.getDiscountAmount() : BigDecimal.ZERO;
        BigDecimal specificTax = line.getSpecificTax() != null ? line.getSpecificTax() : BigDecimal.ZERO;

        if (priceMode == PriceMode.HT) {
            BigDecimal grossHT = qty.multiply(unitPrice);
            BigDecimal discountAmount = grossHT.multiply(discount)
                    .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
            BigDecimal lineAmountHT = grossHT.subtract(discountAmount);
            BigDecimal vatBase = lineAmountHT.add(specificTax);
            BigDecimal vatAmount = vatBase.multiply(vatRate)
                    .divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
            vatAmount = vatAmount.setScale(2, RoundingMode.CEILING);
            BigDecimal lineAmountTTC = lineAmountHT.add(vatAmount);

            line.setLineAmountHT(lineAmountHT.setScale(2, RoundingMode.HALF_UP));
            line.setVatAmount(vatAmount);
            line.setLineAmountTTC(lineAmountTTC.setScale(2, RoundingMode.HALF_UP));
        } else { // TTC
            BigDecimal grossTTC = qty.multiply(unitPrice);
            BigDecimal discountAmount = grossTTC.multiply(discount)
                    .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
            BigDecimal lineAmountTTC = grossTTC.subtract(discountAmount);
            BigDecimal divisor = BigDecimal.ONE.add(vatRate.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP));
            BigDecimal lineAmountHT = lineAmountTTC.divide(divisor, 6, RoundingMode.HALF_UP);
            BigDecimal vatAmount = lineAmountTTC.subtract(lineAmountHT);
            vatAmount = vatAmount.setScale(2, RoundingMode.CEILING);
            lineAmountHT = lineAmountTTC.subtract(vatAmount);
            lineAmountHT = lineAmountHT.setScale(2, RoundingMode.HALF_UP);

            line.setLineAmountHT(lineAmountHT);
            line.setVatAmount(vatAmount);
            line.setLineAmountTTC(lineAmountTTC.setScale(2, RoundingMode.HALF_UP));
        }

        line.setSpecificTax(specificTax.setScale(2, RoundingMode.HALF_UP));
        line.setDiscountAmount(discount.setScale(2, RoundingMode.HALF_UP));
        line.setVatRate(vatRate.setScale(2, RoundingMode.HALF_UP));
    }

    private InvoiceLineResponseDTO mapToResponseDTO(InvoiceLine line) {
        InvoiceLineResponseDTO dto = modelMapper.map(line, InvoiceLineResponseDTO.class);
        dto.setInvoiceId(line.getInvoice().getId());
        if (line.getItem() != null) {
            dto.setItem(modelMapper.map(line.getItem(), ItemResponseDTO.class));
        }
        return dto;
    }
}
