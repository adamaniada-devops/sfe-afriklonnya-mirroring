package com.afriklonnya.sfe.dev.backend.services;

import com.afriklonnya.sfe.dev.backend.entities.CashMovement;
import com.afriklonnya.sfe.dev.backend.entities.Item;
import com.afriklonnya.sfe.dev.backend.entities.StockMovement;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.enums.CashOperationType;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.enums.StockMovementType;
import com.afriklonnya.sfe.dev.backend.repositories.CashMovementRepository;
import com.afriklonnya.sfe.dev.backend.repositories.ItemRepository;
import com.afriklonnya.sfe.dev.backend.repositories.StockMovementRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import com.afriklonnya.sfe.dev.backend.services.v1.CashMovementV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.ElectronicJournalV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.InventoryReportV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.InventoryReportV1Service.InventoryReport;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Spec SFE §2.20 (rapport d'inventaire indépendant) et §2.13 (dépôts et retraits de numéraire).
 */
class InventoryAndCashServiceTest {

    private static final Instant T_FROM = Instant.ofEpochMilli(1_000);
    private static final Instant T_TO = Instant.ofEpochMilli(5_000);

    // ───────────── §2.20 : inventaire ─────────────

    @Test
    void inventaire_reconstitueOuvertureEtClotureDepuisLesMouvements() {
        UUID taxpayerId = UUID.randomUUID();
        ItemRepository itemRepo = mock(ItemRepository.class);
        StockMovementRepository movementRepo = mock(StockMovementRepository.class);
        ElectronicJournalV1Service journal = mock(ElectronicJournalV1Service.class);

        Item item = new Item();
        item.setId(UUID.randomUUID());
        item.setItemCode("ART-1");
        item.setDesignation("Eau 1,5 L");
        item.setItemType(ItemType.LOCBIE);
        item.setUnitPriceHT(new BigDecimal("100"));
        item.setStockQuantity(new BigDecimal("10")); // stock actuel

        when(itemRepo.findByTaxpayerId(taxpayerId)).thenReturn(List.of(item));
        when(movementRepo.findByItemTaxpayerIdOrderByCreatedAtAsc(taxpayerId)).thenReturn(List.of(
                movement(item, "5", StockMovementType.IN, 500),      // avant la période
                movement(item, "-3", StockMovementType.OUT, 2_000),  // dans la période
                movement(item, "1", StockMovementType.ADJUST, 3_000),// dans la période
                movement(item, "4", StockMovementType.IN, 6_000)     // après la période
        ));

        InventoryReportV1Service service = new InventoryReportV1Service(itemRepo, movementRepo, journal);
        InventoryReport report = service.generate(taxpayerId, T_FROM, T_TO);

        assertEquals(1, report.lines().size());
        var line = report.lines().get(0);
        assertEquals(0, new BigDecimal("8").compareTo(line.openingStock()), "ouverture");
        assertEquals(0, BigDecimal.ZERO.compareTo(line.entries()), "entrées");
        assertEquals(0, new BigDecimal("-3").compareTo(line.exits()), "sorties");
        assertEquals(0, BigDecimal.ONE.compareTo(line.adjustments()), "ajustements");
        assertEquals(0, new BigDecimal("6").compareTo(line.closingStock()), "clôture");
        assertEquals(0, new BigDecimal("600.00").compareTo(line.closingValueHT()), "valeur de clôture");
        assertFalse(line.negativeStock());
        verify(journal).logEvent(any());
    }

    @Test
    void inventaire_signaleUnStockNegatif() {
        UUID taxpayerId = UUID.randomUUID();
        ItemRepository itemRepo = mock(ItemRepository.class);
        StockMovementRepository movementRepo = mock(StockMovementRepository.class);
        ElectronicJournalV1Service journal = mock(ElectronicJournalV1Service.class);

        Item item = new Item();
        item.setId(UUID.randomUUID());
        item.setItemCode("ART-2");
        item.setItemType(ItemType.LOCBIE);
        item.setUnitPriceHT(BigDecimal.TEN);
        item.setStockQuantity(new BigDecimal("-2"));

        when(itemRepo.findByTaxpayerId(taxpayerId)).thenReturn(List.of(item));
        when(movementRepo.findByItemTaxpayerIdOrderByCreatedAtAsc(taxpayerId)).thenReturn(List.of());

        InventoryReport report = new InventoryReportV1Service(itemRepo, movementRepo, journal)
                .generate(taxpayerId, T_FROM, T_TO);

        assertTrue(report.lines().get(0).negativeStock());
        assertEquals(1, report.negativeStockCount());
    }

    @Test
    void inventaire_refuseUnePeriodeInverse() {
        InventoryReportV1Service service = new InventoryReportV1Service(
                mock(ItemRepository.class), mock(StockMovementRepository.class), mock(ElectronicJournalV1Service.class));
        assertThrows(IllegalArgumentException.class,
                () -> service.generate(UUID.randomUUID(), T_TO, T_FROM));
    }

    // ───────────── §2.13 : dépôts et retraits de numéraire ─────────────

    @Test
    void numeraire_depotValideEstEnregistreEtJournalise() {
        UUID taxpayerId = UUID.randomUUID();
        TaxpayerRepository taxpayerRepo = mock(TaxpayerRepository.class);
        CashMovementRepository cashRepo = mock(CashMovementRepository.class);
        ElectronicJournalV1Service journal = mock(ElectronicJournalV1Service.class);
        when(taxpayerRepo.findById(taxpayerId)).thenReturn(Optional.of(mock(Taxpayer.class)));
        when(cashRepo.save(any(CashMovement.class))).thenAnswer(inv -> inv.getArgument(0));

        CashMovement saved = new CashMovementV1Service(cashRepo, taxpayerRepo, journal)
                .record(taxpayerId, CashOperationType.DEPOT, new BigDecimal("50000"), "Versement banque", "BP-1");

        assertEquals(0, new BigDecimal("50000.00").compareTo(saved.getAmount()));
        assertEquals(CashOperationType.DEPOT, saved.getOperationType());
        verify(journal).logEvent(any());
    }

    @Test
    void numeraire_montantNulOuNegatif_estRefuse() {
        CashMovementV1Service service = cashService();
        assertThrows(IllegalStateException.class,
                () -> service.record(UUID.randomUUID(), CashOperationType.RETRAIT, BigDecimal.ZERO, null, null));
        assertThrows(IllegalStateException.class,
                () -> service.record(UUID.randomUUID(), CashOperationType.RETRAIT, new BigDecimal("-10"), null, null));
    }

    @Test
    void numeraire_plusDeDeuxDecimales_estRefuse() {
        CashMovementV1Service service = cashService();
        assertThrows(IllegalStateException.class,
                () -> service.record(UUID.randomUUID(), CashOperationType.DEPOT, new BigDecimal("10.005"), null, null));
    }

    // ───────────── Fabriques ─────────────

    private static StockMovement movement(Item item, String qty, StockMovementType type, long epochMillis) {
        StockMovement m = new StockMovement();
        m.setItem(item);
        m.setQuantity(new BigDecimal(qty));
        m.setMovementType(type);
        m.setCreatedAt(Instant.ofEpochMilli(epochMillis));
        return m;
    }

    private static CashMovementV1Service cashService() {
        TaxpayerRepository taxpayerRepo = mock(TaxpayerRepository.class);
        when(taxpayerRepo.findById(any())).thenReturn(Optional.of(mock(Taxpayer.class)));
        return new CashMovementV1Service(mock(CashMovementRepository.class), taxpayerRepo,
                mock(ElectronicJournalV1Service.class));
    }
}
