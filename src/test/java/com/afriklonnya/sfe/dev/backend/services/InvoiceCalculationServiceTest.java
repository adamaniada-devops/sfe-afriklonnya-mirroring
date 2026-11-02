package com.afriklonnya.sfe.dev.backend.services;

import com.afriklonnya.sfe.dev.backend.entities.Invoice;
import com.afriklonnya.sfe.dev.backend.entities.InvoiceLine;
import com.afriklonnya.sfe.dev.backend.entities.Item;
import com.afriklonnya.sfe.dev.backend.entities.TaxGroup;
import com.afriklonnya.sfe.dev.backend.enums.PriceMode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Cas de référence des exigences SFE 6.1 à 6.7 (calcul par groupe de taxation).
 */
class InvoiceCalculationServiceTest {

    private final InvoiceCalculationService service = new InvoiceCalculationService();

    @Test
    void modeHt_tvaParGroupe_arrondiSuperieur() {
        // Groupe B (18 %) : base = 1000 + 100,01 = 1100,01 ; TVA = 198,0018 → 198,01 (arrondi supérieur, 6.7)
        Invoice invoice = invoice(PriceMode.HT,
                line("B", "18", "1", "1000"),
                line("B", "18", "1", "100.01"));

        service.calculateInvoice(invoice);

        assertEquals(new BigDecimal("1100.01"), invoice.getTotalHT());
        assertEquals(new BigDecimal("198.01"), invoice.getTotalVAT());
        assertEquals(new BigDecimal("1298.02"), invoice.getTotalTTC());
    }

    @Test
    void modeTtc_tvaExtraiteDuTtcDuGroupe() {
        // Groupe B (18 %) : TTC = 1180 → TVA = 1180 × 18 / 118 = 180,00 ; HT = 1000
        Invoice invoice = invoice(PriceMode.TTC, line("B", "18", "1", "1180"));

        service.calculateInvoice(invoice);

        assertEquals(new BigDecimal("1000.00"), invoice.getTotalHT());
        assertEquals(new BigDecimal("180.00"), invoice.getTotalVAT());
        assertEquals(new BigDecimal("1180.00"), invoice.getTotalTTC());
    }

    @Test
    void quantiteAPlusDeTroisDecimales_estRefusee() {
        Invoice invoice = invoice(PriceMode.HT, line("B", "18", "1.2345", "100"));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.calculateInvoice(invoice));
        assertEquals(true, ex.getMessage().contains("Exigence 6.1"));
    }

    @Test
    void quantiteAvecTroisDecimales_estAcceptee() {
        Invoice invoice = invoice(PriceMode.HT, line("B", "18", "1.125", "100"));

        service.calculateInvoice(invoice);

        assertEquals(new BigDecimal("112.50"), invoice.getTotalHT());
    }

    @Test
    void modeTtc_taxeSpecifiqueAjouteeAuTtc() {
        // §6.9 : TTC saisi 1180 hors taxe spécifique ; taxe spécifique 100 ajoutée → total 1280
        // TVA = 1280 × 18 / 118 = 195,2542 → 195,26 (arrondi supérieur) ; HT = 1180 − 195,26 = 984,74
        InvoiceLine line = line("B", "18", "1", "1180");
        line.setSpecificTax(new BigDecimal("100"));
        Invoice invoice = invoice(PriceMode.TTC, line);

        service.calculateInvoice(invoice);

        assertEquals(new BigDecimal("1280.00"), invoice.getTotalTTC());
        assertEquals(new BigDecimal("195.26"), invoice.getTotalVAT());
        assertEquals(new BigDecimal("984.74"), invoice.getTotalHT());
    }

    @Test
    void prixUnitaireAPlusDeDeuxDecimales_estRefuse() {
        Invoice invoice = invoice(PriceMode.HT, line("B", "18", "1", "100.125"));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.calculateInvoice(invoice));
        assertEquals(true, ex.getMessage().contains("2 décimales"));
    }

    @Test
    void synthese_parGroupe_etTotalEnLettres() {
        // Spec §3.o à §3.q : groupe B 18 % (1 000 HT) et groupe C 10 % (500 HT)
        Invoice invoice = invoice(PriceMode.HT,
                line("B", "18", "1", "1000"),
                line("C", "10", "1", "500"));

        service.calculateInvoice(invoice);
        List<InvoiceCalculationService.GroupSummary> summary = service.summarizeByGroup(invoice);

        assertEquals(2, summary.size());
        assertEquals(0, new BigDecimal("1000.00").compareTo(summary.get(0).salesHT()));
        assertEquals(0, new BigDecimal("180.00").compareTo(summary.get(0).taxAmount()));
        assertEquals(0, new BigDecimal("500.00").compareTo(summary.get(1).taxableBase()));
        assertEquals(0, new BigDecimal("50.00").compareTo(summary.get(1).taxAmount()));
        // Total TTC = 1 500 + 180 + 50 = 1 730
        assertEquals(0, new BigDecimal("1730.00").compareTo(invoice.getTotalTTC()));
        assertEquals("Mille sept cent trente francs CFA", invoice.getTotalAmountInWords());
    }

    @Test
    void psvb_calculeSurTtcEtPersiste() {
        // PSVB groupe A (2 %) sur TTC 1180 → 23,60 (spec §6.10)
        Invoice invoice = invoice(PriceMode.TTC, line("B", "18", "1", "1180"));
        com.afriklonnya.sfe.dev.backend.entities.WithholdingTaxGroup psvb =
                new com.afriklonnya.sfe.dev.backend.entities.WithholdingTaxGroup();
        psvb.setTaxRate(new BigDecimal("2"));
        invoice.setPsvbGroup(psvb);

        service.calculateInvoice(invoice);

        assertEquals(new BigDecimal("23.60"), invoice.getPsvbAmount());
    }

    // ───────────── Fabriques de données de test ─────────────

    private static Invoice invoice(PriceMode mode, InvoiceLine... lines) {
        Invoice invoice = new Invoice();
        invoice.setPriceMode(mode);
        List<InvoiceLine> list = new ArrayList<>();
        for (InvoiceLine line : lines) {
            line.setInvoice(invoice);
            list.add(line);
        }
        invoice.setLines(list);
        return invoice;
    }

    private static InvoiceLine line(String groupLabel, String rate, String qty, String unitPrice) {
        TaxGroup group = new TaxGroup();
        group.setLabel(groupLabel);
        group.setVatRate(new BigDecimal(rate));

        Item item = new Item();
        item.setDefaultTaxGroup(group);

        InvoiceLine line = new InvoiceLine();
        line.setItem(item);
        line.setItemCode("ART");
        line.setItemDesignation("Article test");
        line.setQuantity(new BigDecimal(qty));
        line.setUnitPriceHT(new BigDecimal(unitPrice));
        line.setVatRate(new BigDecimal(rate));
        return line;
    }
}
