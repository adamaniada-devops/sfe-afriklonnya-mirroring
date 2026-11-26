package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.ReportType;
import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import com.afriklonnya.sfe.dev.backend.services.InvoiceCalculationService;
import com.afriklonnya.sfe.dev.backend.utils.IpUtils;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReportService {

    private static final ZoneOffset REFERENCE_ZONE = ZoneOffset.UTC;
    /** ISF non encore attribué/configuré : l'IFU ne doit jamais servir d'ISF (spec §1.1, §2.3). */
    private static final String ISF_NON_ATTRIBUE = "non attribué";

    /** ISF du contribuable (attribué par l'Administration), sinon marqueur explicite. */
    private static String isfOf(Taxpayer taxpayer) {
        String isf = taxpayer != null ? taxpayer.getIsf() : null;
        return isf != null && !isf.isBlank() ? isf : ISF_NON_ATTRIBUE;
    }

    private final ReportRepository reportRepository;
    private final InvoiceRepository invoiceRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final SystemParameterRepository systemParameterRepository;
    private final ElectronicJournalV1Service journalService;
    private final UserUtils userUtils;
    private final com.afriklonnya.sfe.dev.backend.services.InvoiceCalculationService invoiceCalculationService;

    private final ObjectMapper jsonMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    // ===================== RAPPORT X =====================

    @Transactional
    public ReportResponse generateXReport(UUID taxpayerId, ReportGenerateRequest request) {
        Objects.requireNonNull(request, "La requête de génération ne peut pas être nulle.");

        Taxpayer taxpayer = getTaxpayer(taxpayerId);
        LocalDateTime start;
        LocalDateTime end;
        ReportType reportType;
        String label;

        if (request.isPeriodic()) {
            if (request.getPeriodStart() == null || request.getPeriodEnd() == null) {
                throw new IllegalArgumentException(
                        "Les dates periodStart et periodEnd sont obligatoires "
                                + "pour un rapport X périodique.");
            }
            start = request.getPeriodStart();
            end = request.getPeriodEnd();
            validatePeriod(start, end);

            reportType = ReportType.X_PERIODIC;
            label = "X-Report périodique";
        } else {
            // Spec §4.2 : X quotidien = période écoulée depuis le dernier Z-rapport (antérieur à maintenant)
            Optional<Report> lastZ = reportRepository.findLastZReportBefore(taxpayerId, nowUtc());
            start = lastZ
                    .map(Report::getPeriodEnd)
                    .orElseGet(() -> nowUtc()
                            .withHour(0).withMinute(0).withSecond(0).withNano(0));
            end = nowUtc();

            reportType = ReportType.X_DAILY;
            label = "X-Report quotidien";
        }

        List<Invoice> invoices = invoiceRepository
                .findByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(taxpayerId, start, end);

        ReportXZContent content = buildXZContent(invoices, taxpayer);
        Report report = saveReport(taxpayer, reportType, start, end, content, null, false);

        journalize("GENERATE_X_REPORT", report,
                label + " généré sur [" + start + " → " + end + "]");

        return toResponseDTO(report, content);
    }

    // ===================== RAPPORT Z =====================

    @Transactional
    public ReportResponse generateZReport(UUID taxpayerId) {
        Taxpayer taxpayer = getTaxpayer(taxpayerId);
        LocalDateTime end = nowUtc();
        // Spec §4.1 : le Z couvre la période écoulée depuis le dernier Z-rapport
        LocalDateTime start = reportRepository.findLastZReportBefore(taxpayerId, end)
                .map(Report::getPeriodEnd)
                .orElseGet(() -> end.withHour(0).withMinute(0).withSecond(0).withNano(0));

        List<Invoice> invoices = invoiceRepository
                .findByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(taxpayerId, start, end);

        ReportXZContent content = buildXZContent(invoices, taxpayer);
        Integer zSeq = getNextSequence(taxpayerId, "Z_SEQUENCE");
        Report report = saveReport(taxpayer, ReportType.Z, start, end, content, zSeq, true);

        updateSystemParam(taxpayerId, "LAST_Z_DATE", end);
        journalize("GENERATE_Z_REPORT", report, "Z-Report séquence " + zSeq);

        return toResponseDTO(report, content);
    }

    // ===================== RAPPORT A =====================

    @Transactional
    public ReportResponse generateAReport(UUID taxpayerId) {
        Taxpayer taxpayer = getTaxpayer(taxpayerId);
        LocalDateTime end = nowUtc();
        // Spec §5.1 : l'A-rapport couvre la période depuis le rapport A précédent
        LocalDateTime start = reportRepository.findLastReportByType(taxpayerId, ReportType.A)
                .map(Report::getPeriodEnd)
                .orElseGet(() -> end.withHour(0).withMinute(0).withSecond(0).withNano(0));

        List<Invoice> invoices = invoiceRepository
                .findByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(taxpayerId, start, end);

        ReportAContent content = buildAContent(invoices, taxpayer);
        Integer aSeq = getNextSequence(taxpayerId, "A_SEQUENCE");
        Report report = saveReport(taxpayer, ReportType.A, start, end, content, aSeq, false);

        updateSystemParam(taxpayerId, "LAST_A_DATE", end);
        journalize("GENERATE_A_REPORT", report, "A-Report séquence " + aSeq);

        return toResponseDTO(report, content);
    }

    // ===================== CLÔTURES MENSUELLE ET ANNUELLE =====================

    /** Clôture mensuelle : période depuis la dernière clôture M (ou le 1er du mois courant). */
    @Transactional
    public ReportResponse generateMonthlyReport(UUID taxpayerId) {
        LocalDateTime now = nowUtc();
        return generateClosure(taxpayerId, ReportType.M, "M_SEQUENCE", "GENERATE_M_REPORT",
                "Clôture mensuelle",
                now.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0));
    }

    /** Clôture annuelle : période depuis la dernière clôture Y (ou le 1er janvier courant). */
    @Transactional
    public ReportResponse generateYearlyReport(UUID taxpayerId) {
        LocalDateTime now = nowUtc();
        return generateClosure(taxpayerId, ReportType.Y, "Y_SEQUENCE", "GENERATE_Y_REPORT",
                "Clôture annuelle",
                now.withDayOfYear(1).withHour(0).withMinute(0).withSecond(0).withNano(0));
    }

    private ReportResponse generateClosure(UUID taxpayerId, ReportType type, String sequenceKey,
                                           String eventType, String label, LocalDateTime defaultStart) {
        Taxpayer taxpayer = getTaxpayer(taxpayerId);
        LocalDateTime end = nowUtc();
        LocalDateTime start = reportRepository.findLastReportByType(taxpayerId, type)
                .map(Report::getPeriodEnd)
                .orElse(defaultStart);

        List<Invoice> invoices = invoiceRepository
                .findByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(taxpayerId, start, end);

        ReportXZContent content = buildXZContent(invoices, taxpayer);
        Integer sequence = getNextSequence(taxpayerId, sequenceKey);
        Report report = saveReport(taxpayer, type, start, end, content, sequence, false);

        journalize(eventType, report, label + " séquence " + sequence);
        return toResponseDTO(report, content);
    }

    // ===================== CONSULTATION =====================

    @Transactional(readOnly = true)
    public ReportResponse getReportById(UUID reportId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Rapport introuvable avec l'ID : " + reportId));

        UUID currentTaxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (currentTaxpayerId == null
                || report.getTaxpayer() == null
                || !currentTaxpayerId.equals(report.getTaxpayer().getId())) {
            throw new AccessDeniedException(
                    "Ce rapport n'appartient pas à votre organisation.");
        }

        Object content = deserializeContent(report);
        return toResponseDTO(report, content);
    }

    // ===================== MÉTHODES PRIVÉES =====================

    private LocalDateTime nowUtc() {
        return LocalDateTime.now(REFERENCE_ZONE);
    }

    private Taxpayer getTaxpayer(UUID id) {
        return taxpayerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Contribuable introuvable avec l'ID : " + id));
    }

    private void validatePeriod(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || start.isAfter(end)) {
            throw new IllegalArgumentException(
                    "La période est invalide : start doit être antérieur ou égal à end.");
        }
        LocalDateTime now = nowUtc();
        if (start.isAfter(now)) {
            throw new IllegalArgumentException(
                    "La date de début ne peut pas être dans le futur.");
        }
        if (end.isAfter(now)) {
            throw new IllegalArgumentException(
                    "La date de fin ne peut pas être dans le futur.");
        }
        if (start.plusYears(1).isBefore(end)) {
            throw new IllegalArgumentException(
                    "La période du rapport X ne peut pas excéder 1 an.");
        }
    }

    private ReportXZContent buildXZContent(List<Invoice> invoices, Taxpayer taxpayer) {
        Map<String, ReportXZContent.InvoiceTypeSummary> byType = new HashMap<>();
        Map<String, ReportXZContent.TaxGroupSummary> byTaxGroup = new HashMap<>();
        Map<String, Map<String, ReportXZContent.TaxGroupSummary>> byTypeAndGroup = new HashMap<>();
        Map<String, Long> countByType = new HashMap<>();
        Map<String, BigDecimal> byPayment = new HashMap<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        BigDecimal totalTaxable = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;
        // Spec §4.3 k : montant des remises (et non le pourcentage stocké sur la ligne)
        BigDecimal totalDiscounts = BigDecimal.ZERO;
        // Spec §4.3 l : autres enregistrements réduisant les ventes (avoirs FA / EA)
        BigDecimal adjustments = BigDecimal.ZERO;
        long incomplete = 0;

        for (Invoice inv : invoices) {
            BigDecimal ttc = inv.getTotalTTC() != null ? inv.getTotalTTC() : BigDecimal.ZERO;
            BigDecimal ht = inv.getTotalHT() != null ? inv.getTotalHT() : BigDecimal.ZERO;
            BigDecimal vat = inv.getTotalVAT() != null ? inv.getTotalVAT() : BigDecimal.ZERO;

            totalAmount = totalAmount.add(ttc);
            totalTaxable = totalTaxable.add(ht);
            totalTax = totalTax.add(vat);
            if (inv.getInvoiceType() == InvoiceType.FA || inv.getInvoiceType() == InvoiceType.EA) {
                adjustments = adjustments.add(ttc);
            }

            String type = inv.getInvoiceType().getCode();
            ReportXZContent.InvoiceTypeSummary typeSum = byType.computeIfAbsent(type,
                    k -> ReportXZContent.InvoiceTypeSummary.builder()
                            .totalAmount(BigDecimal.ZERO)
                            .taxableAmount(BigDecimal.ZERO)
                            .taxAmount(BigDecimal.ZERO)
                            .build());
            typeSum.setTotalAmount(typeSum.getTotalAmount().add(ttc));
            typeSum.setTaxableAmount(typeSum.getTaxableAmount().add(ht));
            typeSum.setTaxAmount(typeSum.getTaxAmount().add(vat));

            countByType.merge(type, 1L, Long::sum);

            if (inv.getPayments() != null) {
                inv.getPayments().forEach(p -> {
                    String mode = p.getPaymentMode().name();
                    byPayment.merge(mode, p.getAmount(), BigDecimal::add);
                });
            }

            if (inv.getLines() != null) {
                for (InvoiceLine line : inv.getLines()) {
                    totalDiscounts = totalDiscounts.add(discountAmountOf(line));
                }
            }

            // Spec §4.3 h et §6.6–6.7 : groupes calculés avec la règle officielle, ventilés par type de facture
            for (InvoiceCalculationService.GroupSummary g : invoiceCalculationService.summarizeByGroup(inv)) {
                BigDecimal taxable = g.taxableBase();
                BigDecimal tax = g.taxAmount();
                accumulateGroup(byTaxGroup, g.group(), taxable, tax);
                accumulateGroup(byTypeAndGroup.computeIfAbsent(type, k -> new HashMap<>()), g.group(), taxable, tax);
            }

            if (inv.getStatus() != null
                    && !inv.getStatus().name().equals("CERTIFIED")
                    && !inv.getStatus().name().equals("SYNCHRONIZED")) {
                incomplete++;
            }
        }

        return ReportXZContent.builder()
                .taxpayerName(taxpayer.getTradeName())
                .ifu(taxpayer.getIfu())
                .isf(isfOf(taxpayer))
                .totalAmount(totalAmount)
                .totalTaxable(totalTaxable)
                .totalTax(totalTax)
                .byInvoiceType(byType)
                .byTaxGroup(byTaxGroup)
                .byInvoiceTypeAndTaxGroup(byTypeAndGroup)
                .countByInvoiceType(countByType)
                .byPaymentMode(byPayment)
                .totalDiscounts(totalDiscounts)
                .otherAdjustments(adjustments)
                .incompleteSalesCount(incomplete)
                .build();
    }

    /** Montant de la remise d'une ligne : base (quantité × prix unitaire) × pourcentage / 100. */
    private static BigDecimal discountAmountOf(InvoiceLine line) {
        if (line.getDiscountAmount() == null || line.getDiscountAmount().signum() <= 0
                || line.getQuantity() == null || line.getUnitPriceHT() == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal base = line.getQuantity().multiply(line.getUnitPriceHT());
        return base.multiply(line.getDiscountAmount())
                .divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
    }

    private static void accumulateGroup(Map<String, ReportXZContent.TaxGroupSummary> target,
                                        String label, BigDecimal taxable, BigDecimal tax) {
        ReportXZContent.TaxGroupSummary ts = target.computeIfAbsent(label,
                k -> ReportXZContent.TaxGroupSummary.builder()
                        .label(label)
                        .totalAmount(BigDecimal.ZERO)
                        .taxableAmount(BigDecimal.ZERO)
                        .taxAmount(BigDecimal.ZERO)
                        .build());
        ts.setTaxableAmount(ts.getTaxableAmount().add(taxable));
        ts.setTaxAmount(ts.getTaxAmount().add(tax));
        ts.setTotalAmount(ts.getTaxableAmount().add(ts.getTaxAmount()));
    }

    private ReportAContent buildAContent(List<Invoice> invoices, Taxpayer taxpayer) {
        Map<String, ReportAContent.ALine> lineMap = new HashMap<>();

        for (Invoice inv : invoices) {
            boolean isAvoir = inv.getInvoiceType() == InvoiceType.FA
                    || inv.getInvoiceType() == InvoiceType.EA;
            for (InvoiceLine line : inv.getLines()) {
                if (line.getItem() == null) continue;
                Item item = line.getItem();
                String code = item.getItemCode();

                ReportAContent.ALine aLine = lineMap.computeIfAbsent(code,
                        k -> ReportAContent.ALine.builder()
                                .itemCode(item.getItemCode())
                                .itemDesignation(item.getDesignation())
                                .unitPriceHT(item.getUnitPriceHT())
                                .taxRate(item.getDefaultTaxGroup() != null
                                        ? item.getDefaultTaxGroup().getVatRate()
                                        : BigDecimal.ZERO)
                                .quantitySold(BigDecimal.ZERO)
                                .quantityReturned(BigDecimal.ZERO)
                                .stockQuantity(item.getStockQuantity() != null
                                        ? item.getStockQuantity()
                                        : BigDecimal.ZERO)
                                .build());

                // Spec §5.1 : catégorie (type d'article) et montant collecté par article
                if (aLine.getItemType() == null && item.getItemType() != null) {
                    aLine.setItemType(item.getItemType().name());
                }
                if (aLine.getCollectedAmountTTC() == null) {
                    aLine.setCollectedAmountTTC(BigDecimal.ZERO);
                }
                if (isAvoir) {
                    aLine.setQuantityReturned(aLine.getQuantityReturned().add(line.getQuantity()));
                } else {
                    aLine.setQuantitySold(aLine.getQuantitySold().add(line.getQuantity()));
                    aLine.setCollectedAmountTTC(aLine.getCollectedAmountTTC().add(
                            Optional.ofNullable(line.getLineAmountTTC()).orElse(BigDecimal.ZERO)));
                }
                aLine.setStockQuantity(item.getStockQuantity() != null
                        ? item.getStockQuantity()
                        : BigDecimal.ZERO);
            }
        }

        return ReportAContent.builder()
                .taxpayerName(taxpayer.getTradeName())
                .ifu(taxpayer.getIfu())
                .isf(isfOf(taxpayer))
                .lines(new ArrayList<>(lineMap.values()))
                .build();
    }

    private Report saveReport(Taxpayer taxpayer, ReportType type,
                              LocalDateTime start, LocalDateTime end,
                              Object content, Integer sequence, boolean dailyClosed) {
        try {
            String json = jsonMapper.writeValueAsString(content);
            Report report = Report.builder()
                    .taxpayer(taxpayer)
                    .reportType(type)
                    .generatedAt(nowUtc())
                    .periodStart(start)
                    .periodEnd(end)
                    .content(json)
                    .sequenceNumber(sequence)
                    .dailyClosed(dailyClosed)
                    .build();
            return reportRepository.save(report);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Erreur de sérialisation du rapport", e);
        }
    }

    private Object deserializeContent(Report report) {
        try {
            if (report.getReportType() == ReportType.A) {
                return jsonMapper.readValue(report.getContent(), ReportAContent.class);
            } else {
                return jsonMapper.readValue(report.getContent(), ReportXZContent.class);
            }
        } catch (JsonProcessingException e) {
            log.error("Erreur de désérialisation du rapport {} : {}",
                    report.getId(), e.getMessage());
            return report.getContent();
        }
    }

    private Integer getNextSequence(UUID taxpayerId, String key) {
        SystemParameter param = systemParameterRepository
                .findByTaxpayerIdAndKey(taxpayerId, key)
                .orElseGet(() -> SystemParameter.builder()
                        .taxpayer(getTaxpayer(taxpayerId))
                        .key(key)
                        .intValue(0)
                        .build());
        int next = param.getIntValue() + 1;
        param.setIntValue(next);
        systemParameterRepository.save(param);
        return next;
    }

    private void updateSystemParam(UUID taxpayerId, String key, LocalDateTime date) {
        SystemParameter param = systemParameterRepository
                .findByTaxpayerIdAndKey(taxpayerId, key)
                .orElseGet(() -> SystemParameter.builder()
                        .taxpayer(getTaxpayer(taxpayerId))
                        .key(key)
                        .build());
        param.setDateValue(date);
        systemParameterRepository.save(param);
    }

    private void journalize(String eventType, Report report, String info) {
        // ✅ IP récupérée via la source unique IpUtils (ajoutée au journal)
        String clientIp = IpUtils.getClientIp();

        journalService.logEvent(ElectronicJournalDTO.EventContext.builder()
                .userId(userUtils.getCurrentUserUsername())
                .eventType(eventType)
                .entityType("REPORT")
                .entityId(report.getId())
                .snapshot(Map.of(
                        "reportId", report.getId().toString(),
                        "type", report.getReportType().name(),
                        "sequence", report.getSequenceNumber() != null
                                ? report.getSequenceNumber() : 0,
                        "info", info
                ))
                .sourceIp(clientIp)
                .additionalInfo(info)
                .build());
    }

    private ReportResponse toResponseDTO(Report report, Object content) {
        return ReportResponse.builder()
                .id(report.getId())
                .taxpayerId(report.getTaxpayer().getId())
                .reportType(report.getReportType().name())
                .reportPdfTemplate(report.getTaxpayer().getReportPdfTemplate() != null
                        ? report.getTaxpayer().getReportPdfTemplate() : PdfTemplate.STANDARD)
                .pdfBrandColor(report.getTaxpayer().getPdfBrandColor())
                .pdfFooter(report.getTaxpayer().getPdfFooter())
                .taxpayerName(report.getTaxpayer().getTradeName())
                .ifu(report.getTaxpayer().getIfu())
                .isf(isfOf(report.getTaxpayer()))
                .generatedAt(report.getGeneratedAt())
                .periodStart(report.getPeriodStart())
                .periodEnd(report.getPeriodEnd())
                .sequenceNumber(report.getSequenceNumber())
                .content(content)
                .build();
    }
}
