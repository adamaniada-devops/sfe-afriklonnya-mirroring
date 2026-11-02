package com.afriklonnya.sfe.dev.backend.services;

import com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportResponse;
import com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportXZContent;
import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.PriceMode;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import com.afriklonnya.sfe.dev.backend.services.v1.ElectronicJournalV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.ReportService;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Spec SFE §4.3 : remises en montant (k), autres enregistrements réduisant les ventes (l),
 * groupes ventilés par type de facture (h).
 */
class ReportContentTest {

    @Test
    void zReport_remisesEnMontant_etAvoirsCommeAutresEnregistrements() {
        UUID taxpayerId = UUID.randomUUID();
        ReportRepository reportRepo = mock(ReportRepository.class);
        InvoiceRepository invoiceRepo = mock(InvoiceRepository.class);
        TaxpayerRepository taxpayerRepo = mock(TaxpayerRepository.class);
        SystemParameterRepository paramRepo = mock(SystemParameterRepository.class);
        ElectronicJournalV1Service journal = mock(ElectronicJournalV1Service.class);
        UserUtils userUtils = mock(UserUtils.class);
        InvoiceCalculationService calc = new InvoiceCalculationService();

        Taxpayer taxpayer = mock(Taxpayer.class);
        when(taxpayer.getTradeName()).thenReturn("Test SARL");
        when(taxpayerRepo.findById(taxpayerId)).thenReturn(Optional.of(taxpayer));
        when(reportRepo.findLastZReportBefore(eq(taxpayerId), any())).thenReturn(Optional.empty());
        when(reportRepo.save(any(Report.class))).thenAnswer(inv -> {
            Report r = inv.getArgument(0);
            r.setId(UUID.randomUUID()); // la persistance attribue l'identifiant
            return r;
        });

        // Facture FV : 2 × 1 000 HT, remise 10 % → remise en montant 200 (et non « 10 »)
        Invoice sale = invoice(calc, InvoiceType.FV, "B", "18", "2", "1000", "10");
        // Facture d'avoir FA : 1 × 500 HT, groupe B 18 % → 590 TTC
        Invoice credit = invoice(calc, InvoiceType.FA, "B", "18", "1", "500", null);
        when(invoiceRepo.findByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(eq(taxpayerId), any(), any()))
                .thenReturn(List.of(sale, credit));

        ReportService service = new ReportService(reportRepo, invoiceRepo, taxpayerRepo, paramRepo,
                journal, userUtils, calc);
        ReportResponse response = service.generateZReport(taxpayerId);
        ReportXZContent content = (ReportXZContent) response.getContent();

        assertEquals(0, new BigDecimal("200.00").compareTo(content.getTotalDiscounts()), "remises en montant");
        assertEquals(0, new BigDecimal("590.00").compareTo(content.getOtherAdjustments()), "avoirs");
        // Ventilation par type (h) : le groupe B apparaît sous FV et sous FA
        assertEquals(true, content.getByInvoiceTypeAndTaxGroup().get("FV").containsKey("B"));
        assertEquals(true, content.getByInvoiceTypeAndTaxGroup().get("FA").containsKey("B"));
    }

    private static Invoice invoice(InvoiceCalculationService calc, InvoiceType type, String group,
                                   String rate, String qty, String unit, String discountPct) {
        TaxGroup tg = new TaxGroup();
        tg.setLabel(group);
        tg.setVatRate(new BigDecimal(rate));
        Item item = new Item();
        item.setDefaultTaxGroup(tg);
        InvoiceLine line = new InvoiceLine();
        line.setItem(item);
        line.setItemCode("ART");
        line.setItemDesignation("Article");
        line.setQuantity(new BigDecimal(qty));
        line.setUnitPriceHT(new BigDecimal(unit));
        line.setVatRate(new BigDecimal(rate));
        if (discountPct != null) {
            line.setDiscountAmount(new BigDecimal(discountPct));
        }
        Invoice invoice = new Invoice();
        invoice.setInvoiceType(type);
        invoice.setPriceMode(PriceMode.HT);
        invoice.setStatus(com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus.CERTIFIED);
        invoice.setIssueDateTime(LocalDateTime.now());
        line.setInvoice(invoice);
        invoice.setLines(new java.util.ArrayList<>(List.of(line)));
        calc.calculateInvoice(invoice);
        return invoice;
    }
}
