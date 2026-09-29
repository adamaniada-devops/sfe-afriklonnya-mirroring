package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.ReportType;
import com.afriklonnya.sfe.dev.backend.repositories.*;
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
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReportService {

    private final ReportRepository reportRepository;
    private final InvoiceRepository invoiceRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final SystemParameterRepository systemParameterRepository;
    private final ElectronicJournalV1Service journalService;
    private final UserUtils userUtils;

    /** Mapper local, dédié à la sérialisation JSON des contenus de rapport. */
    private final ObjectMapper jsonMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    // ===================== RAPPORT X =====================

    /**
     * Génère un rapport X.
     *
     * <p>Deux modes :</p>
     * <ul>
     *   <li><b>Quotidien</b> ({@code periodic = false}) : la période va du
     *       dernier Z (inclus) jusqu'à maintenant. Les dates fournies dans
     *       la requête sont ignorées.</li>
     *   <li><b>Périodique</b> ({@code periodic = true}) : la période est
     *       celle fournie dans la requête, validée et bornée.</li>
     * </ul>
     *
     * <p>Le type du rapport persisté est {@code X_PERIODIC} ou
     * {@code X_DAILY} selon le mode, ce qui permet de distinguer les deux
     * dans l'historique et le journal électronique.</p>
     *
     * <p>Un rapport X ne clôture PAS la journée : plusieurs X peuvent
     * coexister dans la même journée.</p>
     */
    @Transactional
    public ReportResponse generateXReport(UUID taxpayerId, ReportGenerateRequest request) {
        Objects.requireNonNull(request, "La requête de génération ne peut pas être nulle.");

        Taxpayer taxpayer = getTaxpayer(taxpayerId);
        LocalDateTime start;
        LocalDateTime end;
        ReportType reportType;
        String label;

        if (request.isPeriodic()) {
            // ---- X périodique : période explicite, obligatoire et validée ----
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
            // ---- X quotidien : depuis la fin du dernier Z jusqu'à maintenant ----
            Optional<Report> lastZ = reportRepository.findLastZReport(taxpayerId);
            start = lastZ
                    .map(Report::getPeriodEnd)
                    .orElseGet(() -> LocalDateTime.now()
                            .withHour(0).withMinute(0).withSecond(0).withNano(0));
            end = LocalDateTime.now();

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
        LocalDateTime start = LocalDateTime.now()
                .withHour(0).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime end = LocalDateTime.now();

        if (reportRepository.existsByTaxpayerIdAndReportTypeAndGeneratedAtBetween(
                taxpayerId, ReportType.Z, start, end)) {
            throw new IllegalStateException("Un Z-rapport a déjà été généré aujourd'hui.");
        }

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
        LocalDateTime start = LocalDateTime.now()
                .withHour(0).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime end = LocalDateTime.now();

        if (reportRepository.existsByTaxpayerIdAndReportTypeAndGeneratedAtBetween(
                taxpayerId, ReportType.A, start, end)) {
            throw new IllegalStateException("Un A-rapport a déjà été généré aujourd'hui.");
        }

        List<Invoice> invoices = invoiceRepository
                .findByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(taxpayerId, start, end);

        ReportAContent content = buildAContent(invoices, taxpayer);
        Integer aSeq = getNextSequence(taxpayerId, "A_SEQUENCE");
        Report report = saveReport(taxpayer, ReportType.A, start, end, content, aSeq, false);

        updateSystemParam(taxpayerId, "LAST_A_DATE", end);
        journalize("GENERATE_A_REPORT", report, "A-Report séquence " + aSeq);

        return toResponseDTO(report, content);
    }

    // ===================== CONSULTATION =====================

    /**
     * Récupère un rapport par son identifiant.
     *
     * <p>Vérifie que le rapport appartient bien au taxpayer de l'utilisateur
     * connecté. Renvoie {@link AccessDeniedException} sinon, afin d'éviter
     * qu'un utilisateur puisse lire les rapports d'une autre organisation
     * en devinant un UUID.</p>
     */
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

    private Taxpayer getTaxpayer(UUID id) {
        return taxpayerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Contribuable introuvable avec l'ID : " + id));
    }

    /**
     * Valide une période fournie pour un rapport X périodique.
     *
     * <ul>
     *   <li>start &le; end ;</li>
     *   <li>start et end ne peuvent être dans le futur ;</li>
     *   <li>la période ne peut excéder 1 an.</li>
     * </ul>
     */
    private void validatePeriod(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || start.isAfter(end)) {
            throw new IllegalArgumentException(
                    "La période est invalide : start doit être antérieur ou égal à end.");
        }
        LocalDateTime now = LocalDateTime.now();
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
        Map<String, Long> countByType = new HashMap<>();
        Map<String, BigDecimal> byPayment = new HashMap<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        BigDecimal totalTaxable = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;
        AtomicReference<BigDecimal> discountsRef = new AtomicReference<>(BigDecimal.ZERO);
        BigDecimal adjustments = BigDecimal.ZERO;
        long incomplete = 0;

        for (Invoice inv : invoices) {
            BigDecimal ttc = inv.getTotalTTC() != null ? inv.getTotalTTC() : BigDecimal.ZERO;
            BigDecimal ht = inv.getTotalHT() != null ? inv.getTotalHT() : BigDecimal.ZERO;
            BigDecimal vat = inv.getTotalVAT() != null ? inv.getTotalVAT() : BigDecimal.ZERO;

            totalAmount = totalAmount.add(ttc);
            totalTaxable = totalTaxable.add(ht);
            totalTax = totalTax.add(vat);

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
                inv.getLines().forEach(line -> {
                    if (line.getDiscountAmount() != null
                            && line.getDiscountAmount().compareTo(BigDecimal.ZERO) > 0) {
                        discountsRef.updateAndGet(current -> current.add(line.getDiscountAmount()));
                    }

                    TaxGroup tg = (line.getItem() != null && line.getItem().getDefaultTaxGroup() != null)
                            ? line.getItem().getDefaultTaxGroup()
                            : inv.getTaxGroup();
                    if (tg != null) {
                        String label = tg.getLabel();
                        ReportXZContent.TaxGroupSummary ts = byTaxGroup.computeIfAbsent(label,
                                k -> ReportXZContent.TaxGroupSummary.builder()
                                        .label(label)
                                        .totalAmount(BigDecimal.ZERO)
                                        .taxableAmount(BigDecimal.ZERO)
                                        .taxAmount(BigDecimal.ZERO)
                                        .build());
                        ts.setTotalAmount(ts.getTotalAmount().add(
                                Optional.ofNullable(line.getLineAmountTTC()).orElse(BigDecimal.ZERO)));
                        ts.setTaxableAmount(ts.getTaxableAmount().add(
                                Optional.ofNullable(line.getLineAmountHT()).orElse(BigDecimal.ZERO)));
                        ts.setTaxAmount(ts.getTaxAmount().add(
                                Optional.ofNullable(line.getVatAmount()).orElse(BigDecimal.ZERO)));
                    }
                });
            }

            if (inv.getStatus() != null
                    && !inv.getStatus().name().equals("CERTIFIED")
                    && !inv.getStatus().name().equals("SYNCHRONIZED")) {
                incomplete++;
            }
        }

        BigDecimal totalDiscounts = discountsRef.get();

        return ReportXZContent.builder()
                .taxpayerName(taxpayer.getTradeName())
                .ifu(taxpayer.getIfu())
                .isf(taxpayer.getIfu())
                .totalAmount(totalAmount)
                .totalTaxable(totalTaxable)
                .totalTax(totalTax)
                .byInvoiceType(byType)
                .byTaxGroup(byTaxGroup)
                .countByInvoiceType(countByType)
                .byPaymentMode(byPayment)
                .totalDiscounts(totalDiscounts)
                .otherAdjustments(adjustments)
                .incompleteSalesCount(incomplete)
                .build();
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

                if (isAvoir) {
                    aLine.setQuantityReturned(aLine.getQuantityReturned().add(line.getQuantity()));
                } else {
                    aLine.setQuantitySold(aLine.getQuantitySold().add(line.getQuantity()));
                }
                aLine.setStockQuantity(item.getStockQuantity() != null
                        ? item.getStockQuantity()
                        : BigDecimal.ZERO);
            }
        }

        return ReportAContent.builder()
                .taxpayerName(taxpayer.getTradeName())
                .ifu(taxpayer.getIfu())
                .isf(taxpayer.getIfu())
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
                    .generatedAt(LocalDateTime.now())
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
        journalService.logEventAsync(ElectronicJournalDTO.EventContext.builder()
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
                .additionalInfo(info)
                .build());
    }

    private ReportResponse toResponseDTO(Report report, Object content) {
        return ReportResponse.builder()
                .id(report.getId())
                .reportType(report.getReportType().name())
                .taxpayerName(report.getTaxpayer().getTradeName())
                .ifu(report.getTaxpayer().getIfu())
                .isf(report.getTaxpayer().getIfu())
                .generatedAt(report.getGeneratedAt())
                .periodStart(report.getPeriodStart())
                .periodEnd(report.getPeriodEnd())
                .sequenceNumber(report.getSequenceNumber())
                .content(content)
                .build();
    }
}
