package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.CustomerDTO.CustomerResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceDTO.*;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceLineDTO.InvoiceLineResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceLineDTO.InvoiceLineUpdateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.PointOfSaleDTO.PointOfSaleResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.TaxGroupDTO.TaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.TaxpayerDTO.TaxpayerResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.WithholdingTaxGroupDTO.WithholdingTaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceApprovalStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.enums.AvoirNature;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import com.afriklonnya.sfe.dev.backend.services.InvoiceCalculationService;
import com.afriklonnya.sfe.dev.backend.utils.IpUtils;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceV1Service {

    private static final String INVOICE_NOT_FOUND = "Facture introuvable avec l'id : ";

    private final ItemRepository itemRepository;
    private final InvoiceRepository invoiceRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ParameterTableService parameterTableService;
    private final PointOfSaleRepository pointOfSaleRepository;
    private final CustomerRepository customerRepository;
    private final TaxGroupRepository taxGroupRepository;
    private final WithholdingTaxGroupRepository withholdingTaxGroupRepository;
    private final InvoiceLineRepository invoiceLineRepository;
    /** Spec SFE §2.27 : au moins 8 lignes de commentaire, codes officiels A à H (annexe « Lignes de commentaires »). */
    private static final int MAX_COMMENT_LINES = 8;
    private static final Set<String> OFFICIAL_COMMENT_CODES = Set.of("A", "B", "C", "D", "E", "F", "G", "H");

    private final PaymentRepository paymentRepository;
    private final CommentLineRepository commentLineRepository;
    private final InvoiceCalculationService calculationService;
    private final StockMovementV1Service stockMovementService;

    private final ModelMapper modelMapper;
    private final ElectronicJournalV1Service journalService;
    private final UserUtils userUtils;
    private final InvoiceApprovalService approvalService;

    @PersistenceContext
    private EntityManager entityManager;

    // ==================== MÉTHODES UTILITAIRES POUR LE STOCK ====================

    private boolean isPhysicalGood(Item item) {
        if (item == null) return false;
        ItemType type = item.getItemType();
        return type == ItemType.LOCBIE || type == ItemType.IMPBIE;
    }

    private void applyStockImpact(List<InvoiceLine> lines, InvoiceType invoiceType, String invoiceNumber) {
        boolean isAvoir = invoiceType == InvoiceType.FA || invoiceType == InvoiceType.EA;

        for (InvoiceLine line : lines) {
            if (!isPhysicalGood(line.getItem())) continue;

            if (isAvoir) {
                stockMovementService.addStock(
                        line.getItem().getId(),
                        line.getQuantity(),
                        invoiceNumber,
                        "Avoir client - Type: " + invoiceType.getCode()
                );
                log.debug("Stock AJOUTÉ pour l'article {} (avoir) : {} unités", line.getItem().getItemCode(), line.getQuantity());
            } else {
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
                stockMovementService.removeStock(
                        line.getItem().getId(),
                        line.getQuantity(),
                        invoiceNumber
                );
                log.debug("Stock RETIRÉ pour l'article {} (vente) : {} unités", line.getItem().getItemCode(), line.getQuantity());
            }
        }
    }

    private void revertStockImpact(List<InvoiceLine> lines, InvoiceType invoiceType, String invoiceNumber) {
        boolean isAvoir = invoiceType == InvoiceType.FA || invoiceType == InvoiceType.EA;

        for (InvoiceLine line : lines) {
            if (!isPhysicalGood(line.getItem())) continue;

            if (isAvoir) {
                stockMovementService.removeStock(
                        line.getItem().getId(),
                        line.getQuantity(),
                        invoiceNumber
                );
                log.debug("ANNULATION : Stock RETIRÉ pour l'article {} (annulation d'avoir)", line.getItem().getItemCode());
            } else {
                stockMovementService.addStock(
                        line.getItem().getId(),
                        line.getQuantity(),
                        invoiceNumber,
                        "Annulation de facture ou remplacement de ligne"
                );
                log.debug("ANNULATION : Stock AJOUTÉ pour l'article {} (annulation de vente)", line.getItem().getItemCode());
            }
        }
    }

    private void revertStockImpact(Invoice invoice) {
        if (invoice.getLines() == null || invoice.getLines().isEmpty()) return;
        revertStockImpact(invoice.getLines(), invoice.getInvoiceType(), invoice.getInvoiceNumber());
    }

    // ==================== CREATE ====================

    /**
     * Crée une nouvelle facture pour l'utilisateur connecté.
     *
     * <p><b>⚠️ Diagnostic amélioré :</b> si aucun taxpayer n'est associé à
     * l'utilisateur, on distingue explicitement deux cas :</p>
     * <ul>
     *   <li>Utilisateur non authentifié (userId == null) → 401/422</li>
     *   <li>Utilisateur authentifié mais sans taxpayer lié en base → 422</li>
     * </ul>
     * <p>Le message commence systématiquement par "Aucun" pour être intercepté
     * par le {@code GlobalExceptionHandler} et renvoyé en <b>422 Unprocessable Entity</b>
     * au lieu d'un <b>500 Internal Server Error</b> opaque.</p>
     */
    @Transactional
    public InvoiceResponseDTO createInvoice(InvoiceCreateDTO createDTO) {

        // ─────────────────────────────────────────────────────────────────────────────
        // 1. Résolution du taxpayer associé à l'utilisateur connecté
        // ─────────────────────────────────────────────────────────────────────────────
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();

        if (taxpayerId == null) {
            // Diagnostic exhaustif pour identifier la cause racine
            UUID currentUserId = UserUtils.getCurrentUserId();
            String username = userUtils.getCurrentUserUsername();
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            boolean authPresent = auth != null;
            boolean authAuthenticated = auth != null && auth.isAuthenticated();

            log.error("[InvoiceV1Service] Échec de création de facture : " +
                            "impossible de résoudre le taxpayer. " +
                            "userId={}, username={}, authPresent={}, authAuthenticated={}",
                    currentUserId, username, authPresent, authAuthenticated);

            // Cas 1 : utilisateur non authentifié
            if (currentUserId == null) {
                throw new IllegalStateException(
                        "Aucun utilisateur authentifié dans le contexte de sécurité. " +
                                "Veuillez vous reconnecter et réessayer.");
            }

            // Cas 2 : utilisateur authentifié mais sans taxpayer lié en base
            throw new IllegalStateException(
                    String.format("Aucun contribuable associé à votre compte utilisateur '%s'. " +
                                    "Veuillez contacter un administrateur pour lier votre compte à un contribuable " +
                                    "(colonne users.taxpayer_id).",
                            username != null ? username : "?"));
        }

        // ─────────────────────────────────────────────────────────────────────────────
        // 2. Résolution des entités liées
        // ─────────────────────────────────────────────────────────────────────────────
        PointOfSale pointOfSale = getDefaultPointOfSaleForTaxpayer(taxpayerId);
        Taxpayer taxpayer = findTaxpayer(taxpayerId);
        Customer customer = findCustomer(createDTO.getCustomerId());
        WithholdingTaxGroup psvbGroup = findWithholdingTaxGroup(createDTO.getPsvbGroupId());
        TaxGroup taxGroup = createDTO.getTaxGroupId() != null ? findTaxGroup(createDTO.getTaxGroupId()) : null;

        // ─────────────────────────────────────────────────────────────────────────────
        // 3. Construction de l'en-tête (nouvelle facture ou duplicata)
        // ─────────────────────────────────────────────────────────────────────────────
        final Invoice invoice;
        if (createDTO.isDuplicate()) {
            invoice = buildDuplicateHeader(createDTO, taxpayer, pointOfSale, customer, taxGroup, psvbGroup);
        } else {
            invoice = buildNewInvoiceHeader(createDTO, taxpayer, pointOfSale, customer, taxGroup, psvbGroup);
        }

        // ─────────────────────────────────────────────────────────────────────────────
        // 4. Mapping des lignes
        // ─────────────────────────────────────────────────────────────────────────────
        List<InvoiceLine> lines = new ArrayList<>();
        if (createDTO.getLines() != null && !createDTO.getLines().isEmpty()) {
            lines = createDTO.getLines().stream()
                    .map(lineDTO -> mapToInvoiceLine(lineDTO, invoice))
                    .collect(Collectors.toList());
            invoice.setLines(lines);
        }

        // ─────────────────────────────────────────────────────────────────────────────
        // 5. Mapping des paiements
        // ─────────────────────────────────────────────────────────────────────────────
        if (createDTO.getPayments() != null && !createDTO.getPayments().isEmpty()) {
            List<Payment> payments = createDTO.getPayments().stream()
                    .map(payDTO -> mapToPayment(payDTO, invoice))
                    .collect(Collectors.toList());
            invoice.setPayments(payments);
        }

        // ─────────────────────────────────────────────────────────────────────────────
        // 6. Mapping des commentaires
        // ─────────────────────────────────────────────────────────────────────────────
        if (createDTO.getComments() != null && !createDTO.getComments().isEmpty()) {
            List<CommentLine> comments = createDTO.getComments().stream()
                    .map(comDTO -> mapToCommentLine(comDTO, invoice))
                    .collect(Collectors.toList());
            invoice.setComments(comments);
        }

        // ─────────────────────────────────────────────────────────────────────────────
        // 7. Calculs et validation
        // ─────────────────────────────────────────────────────────────────────────────
        Invoice calculatedInvoice = calculationService.calculateInvoice(invoice);
        validateInvoiceAmounts(calculatedInvoice);

        // ─────────────────────────────────────────────────────────────────────────────
        // 8. Persistence
        // ─────────────────────────────────────────────────────────────────────────────
        Invoice savedInvoice = invoiceRepository.save(calculatedInvoice);

        // ─────────────────────────────────────────────────────────────────────────────
        // 9. Impact sur le stock
        // ─────────────────────────────────────────────────────────────────────────────
        if (!lines.isEmpty()) {
            applyStockImpact(lines, savedInvoice.getInvoiceType(), savedInvoice.getInvoiceNumber());
        }

        // ─────────────────────────────────────────────────────────────────────────────
        // 10. Journalisation
        // ─────────────────────────────────────────────────────────────────────────────
        approvalService.onInvoiceInitiated(savedInvoice);

        String userId = userUtils.getCurrentUserUsername();
        String clientIp = IpUtils.getClientIp();

        journalService.logEvent(ElectronicJournalDTO.EventContext.builder()
                .userId(userId != null ? userId : "system")
                .eventType("CREATE_INVOICE")
                .entityType("INVOICE")
                .entityId(savedInvoice.getId())
                .snapshot(savedInvoice)
                .invoiceNumber(savedInvoice.getInvoiceNumber())
                .securityHash(null)
                .sourceIp(clientIp)
                .additionalInfo("Facture créée en brouillon (PENDING_SIGNATURE)")
                .build());

        return mapToResponseDTO(savedInvoice);
    }

    private Invoice buildNewInvoiceHeader(InvoiceCreateDTO dto,
                                          Taxpayer taxpayer,
                                          PointOfSale pointOfSale,
                                          Customer customer,
                                          TaxGroup taxGroup,
                                          WithholdingTaxGroup psvbGroup) {

        String lockKey = dto.getInvoiceType().getCode() + "_" + dto.getYear();
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(:key))")
                .setParameter("key", lockKey)
                .getSingleResult();

        entityManager.flush();

        String number = computeNextInvoiceNumber(dto.getInvoiceType(), dto.getYear());

        Invoice invoice = buildBaseInvoice(dto, taxpayer, pointOfSale, customer, taxGroup, psvbGroup);
        invoice.setInvoiceNumber(number);
        return invoice;
    }

    private Invoice buildDuplicateHeader(InvoiceCreateDTO dto,
                                         Taxpayer taxpayer,
                                         PointOfSale pointOfSale,
                                         Customer customer,
                                         TaxGroup taxGroup,
                                         WithholdingTaxGroup psvbGroup) {
        String originalNumber = dto.getOriginalInvoiceNumber();
        if (originalNumber == null || originalNumber.isBlank()) {
            throw new IllegalArgumentException(
                    "Le numéro de la facture originale est obligatoire pour un duplicata.");
        }
        Invoice original = invoiceRepository
                .findByInvoiceNumberAndYear(originalNumber, dto.getYear())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Facture originale introuvable : " + originalNumber));

        Invoice invoice = buildBaseInvoice(dto, taxpayer, pointOfSale, customer, taxGroup, psvbGroup);
        invoice.setInvoiceNumber(original.getInvoiceNumber());
        invoice.setYear(original.getYear());
        return invoice;
    }

    private Invoice buildBaseInvoice(InvoiceCreateDTO dto,
                                     Taxpayer taxpayer,
                                     PointOfSale pointOfSale,
                                     Customer customer,
                                     TaxGroup taxGroup,
                                     WithholdingTaxGroup psvbGroup) {
        Invoice invoice = modelMapper.map(dto, Invoice.class);

        invoice.setLines(new ArrayList<>());
        invoice.setPayments(new ArrayList<>());
        invoice.setComments(new ArrayList<>());

        String operatorFullName = userUtils.getCurrentUserFullName();
        if (operatorFullName != null) {
            invoice.setOperatorName(operatorFullName);
        }

        // Circuit maker/checker : l'initiateur est l'utilisateur connecté (non modifiable par le client)
        invoice.setInitiatedBy(userUtils.getCurrentUserUsername());
        invoice.setInitiatedAt(Instant.now());
        invoice.setApprovalStatus(InvoiceApprovalStatus.PENDING_VALIDATION);

        invoice.setTaxpayer(taxpayer);
        invoice.setPointOfSale(pointOfSale);
        invoice.setCustomer(customer);
        invoice.setPsvbGroup(psvbGroup);
        if (taxGroup != null) {
            invoice.setTaxGroup(taxGroup);
        }

        if (invoice.getIssueDateTime() == null) {
            invoice.setIssueDateTime(LocalDateTime.now());
        }
        if (invoice.getStatus() == null) {
            invoice.setStatus(InvoiceStatus.PENDING_SIGNATURE);
        }

        return invoice;
    }

    // ==================== GÉNÉRATION DE NUMÉRO ====================

    private String computeNextInvoiceNumber(InvoiceType type, Integer year) {
        String prefix = type.getCode() + "-" + year + "-";

        entityManager.flush();

        Optional<String> lastNumber = invoiceRepository
                .findLastInvoiceNumberByPrefixAndYear(prefix, year);

        int nextSeq = 1;
        if (lastNumber.isPresent()) {
            String num = lastNumber.get();
            String seqPart = num.substring(num.lastIndexOf('-') + 1);
            try {
                nextSeq = Integer.parseInt(seqPart) + 1;
            } catch (NumberFormatException e) {
                log.warn("Numéro de facture mal formé, séquence non incrémentée : {}", num, e);
            }
        }

        String nextNumber = prefix + String.format("%06d", nextSeq);
        log.debug("Prochain numéro de facture pour {}/{} : {}", type.getCode(), year, nextNumber);
        return nextNumber;
    }

    // ==================== READ ====================

    @Transactional(readOnly = true)
    public Page<InvoiceResponseDTO> getAllInvoices(Specification<Invoice> spec, Pageable pageable) {
        Specification<Invoice> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return invoiceRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public InvoiceResponseDTO getInvoiceById(UUID id) {
        Invoice invoice = findInvoiceById(id);
        return mapToResponseDTO(invoice);
    }

    // ==================== UPDATE ====================

    /**
     * Indique si la facture a été certifiée par le MCF (ou ne peut plus être modifiée pour cette raison).
     */
    private boolean isCertifiedInvoice(Invoice invoice) {
        return invoice.getCertifiedBy() != null
                || invoice.getStatus() == InvoiceStatus.CERTIFIED
                || invoice.getStatus() == InvoiceStatus.SYNCHRONIZED
                || invoice.getStatus() == InvoiceStatus.CANCELLED;
    }

    @Transactional
    public InvoiceResponseDTO updateInvoice(InvoiceUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "InvoiceUpdateDTO cannot be null");
        UUID invoiceId = Objects.requireNonNull(updateDTO.getId(), "Invoice ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        Invoice existing = findInvoiceById(invoiceId);

        // Une facture certifiée (ou synchronisée / annulée) n'est plus modifiable : seule une facture
        // d'avoir peut la corriger (procédure DGI).
        if (isCertifiedInvoice(existing)) {
            throw new IllegalStateException("La facture " + existing.getInvoiceNumber()
                    + " est certifiée : elle ne peut plus être modifiée. Établissez une facture d'avoir.");
        }

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "Invoice with id " + invoiceId + " has been modified. Current version: " +
                            existing.getVersion() + ", sent version: " + version);
        }

        boolean hasChanges = false;

        if (updateDTO.getPriceMode() != null && !updateDTO.getPriceMode().equals(existing.getPriceMode())) {
            existing.setPriceMode(updateDTO.getPriceMode());
            hasChanges = true;
        }
        if (updateDTO.getYear() != null && !updateDTO.getYear().equals(existing.getYear())) {
            existing.setYear(updateDTO.getYear());
            hasChanges = true;
        }
        if (updateDTO.getDuplicate() != null) {
            existing.setDuplicate(updateDTO.getDuplicate());
            hasChanges = true;
        }
        if (updateDTO.getIssueDateTime() != null) {
            existing.setIssueDateTime(updateDTO.getIssueDateTime());
            hasChanges = true;
        }
        if (updateDTO.getTimbreQuittance() != null) {
            existing.setTimbreQuittance(updateDTO.getTimbreQuittance());
            hasChanges = true;
        }
        if (updateDTO.getTotalAmountInWords() != null) {
            existing.setTotalAmountInWords(updateDTO.getTotalAmountInWords());
            hasChanges = true;
        }
        if (updateDTO.getOriginalInvoiceNumber() != null) {
            existing.setOriginalInvoiceNumber(updateDTO.getOriginalInvoiceNumber());
            hasChanges = true;
        }
        if (updateDTO.getExemptionCertificateReference() != null) {
            existing.setExemptionCertificateReference(updateDTO.getExemptionCertificateReference());
            hasChanges = true;
        }
        if (updateDTO.getAvoirNature() != null) {
            existing.setAvoirNature(updateDTO.getAvoirNature());
            hasChanges = true;
        }
        if (updateDTO.getStatus() != null) {
            if (updateDTO.getStatus() == InvoiceStatus.CERTIFIED && existing.getStatus() != InvoiceStatus.CERTIFIED) {
                throw new IllegalStateException(
                        "Le statut CERTIFIED ne peut être obtenu que par la certification MCF (POST /certify).");
            }
            existing.setStatus(updateDTO.getStatus());
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (updateDTO.getCustomerId() != null) {
            existing.setCustomer(findCustomer(updateDTO.getCustomerId()));
            hasChanges = true;
        }
        if (updateDTO.getTaxGroupId() != null) {
            existing.setTaxGroup(findTaxGroup(updateDTO.getTaxGroupId()));
            hasChanges = true;
        } else if (updateDTO.getTaxGroupId() == null && existing.getTaxGroup() != null) {
            existing.setTaxGroup(null);
            hasChanges = true;
        }
        if (updateDTO.getPsvbGroupId() != null) {
            existing.setPsvbGroup(findWithholdingTaxGroup(updateDTO.getPsvbGroupId()));
            hasChanges = true;
        }

        if (updateDTO.getLines() != null) {
            List<InvoiceLine> oldLines = new ArrayList<>(existing.getLines());

            if (!oldLines.isEmpty()) {
                revertStockImpact(oldLines, existing.getInvoiceType(), existing.getInvoiceNumber());
                List<UUID> oldIds = oldLines.stream().map(InvoiceLine::getId).collect(Collectors.toList());
                invoiceLineRepository.softDeleteAllById(oldIds);
            }

            List<InvoiceLine> newLines = updateDTO.getLines().stream()
                    .map(lineDTO -> mapToInvoiceLine(lineDTO, existing))
                    .collect(Collectors.toList());

            existing.getLines().clear();
            existing.getLines().addAll(newLines);

            calculationService.calculateInvoice(existing);

            if (!newLines.isEmpty()) {
                applyStockImpact(newLines, existing.getInvoiceType(), existing.getInvoiceNumber());
            }

            hasChanges = true;
        }

        if (updateDTO.getPayments() != null) {
            if (!existing.getPayments().isEmpty()) {
                paymentRepository.softDeleteAllById(
                        existing.getPayments().stream().map(Payment::getId).collect(Collectors.toList()));
            }
            List<Payment> newPayments = updateDTO.getPayments().stream()
                    .map(payDTO -> mapToPayment(payDTO, existing))
                    .collect(Collectors.toList());
            // Mise à jour in-place : Hibernate interdit de remplacer une collection orphanRemoval
            existing.getPayments().clear();
            existing.getPayments().addAll(newPayments);
            hasChanges = true;
        }

        if (updateDTO.getComments() != null) {
            if (!existing.getComments().isEmpty()) {
                commentLineRepository.softDeleteAllById(
                        existing.getComments().stream().map(CommentLine::getId).collect(Collectors.toList()));
            }
            List<CommentLine> newComments = updateDTO.getComments().stream()
                    .map(comDTO -> mapToCommentLine(comDTO, existing))
                    .collect(Collectors.toList());
            // Mise à jour in-place : Hibernate interdit de remplacer une collection orphanRemoval
            existing.getComments().clear();
            existing.getComments().addAll(newComments);
            hasChanges = true;
        }

        Invoice invoiceToReturn = existing;

        if (hasChanges) {
            // Circuit maker/checker : une correction après validation annule la validation
            approvalService.resetValidationIfValidated(existing);
            Invoice recalculated = calculationService.calculateInvoice(existing);
            validateInvoiceAmounts(recalculated);
            invoiceToReturn = invoiceRepository.save(recalculated);

            // Spec §2.23 : toute modification de facture est journalisée
            String userId = userUtils.getCurrentUserUsername();
            journalService.logEvent(ElectronicJournalDTO.EventContext.builder()
                    .userId(userId != null ? userId : "system")
                    .eventType("UPDATE_INVOICE")
                    .entityType("INVOICE")
                    .entityId(invoiceToReturn.getId())
                    .snapshot(invoiceToReturn)
                    .invoiceNumber(invoiceToReturn.getInvoiceNumber())
                    .sourceIp(IpUtils.getClientIp())
                    .additionalInfo("Facture modifiée (statut " + invoiceToReturn.getStatus() + ")")
                    .build());
        }

        return mapToResponseDTO(invoiceToReturn);
    }

    // ==================== HELPERS ====================

    /**
     * Récupère le point de vente par défaut du taxpayer.
     *
     * @throws IllegalStateException si aucun point de vente n'est trouvé
     *                               (message commençant par "Aucun" → intercepté
     *                               par le GlobalExceptionHandler → 422).
     */
    private PointOfSale getDefaultPointOfSaleForTaxpayer(UUID taxpayerId) {
        List<PointOfSale> pointsOfSale = pointOfSaleRepository.findByTaxpayerIdAndDeletedFalse(taxpayerId);
        if (pointsOfSale.isEmpty()) {
            log.warn("[InvoiceV1Service] Aucun point de vente actif trouvé pour le taxpayer '{}'. " +
                    "Veuillez créer un point de vente avant de créer une facture.", taxpayerId);
            throw new IllegalStateException(
                    "Aucun point de vente trouvé pour le contribuable (id=" + taxpayerId + "). " +
                            "Veuillez créer un point de vente avant de créer une facture.");
        }
        return pointsOfSale.get(0);
    }

    public Invoice findInvoiceById(UUID id) {
        return invoiceRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(INVOICE_NOT_FOUND + id));
    }

    private Taxpayer findTaxpayer(UUID id) {
        return taxpayerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Contribuable introuvable : " + id));
    }

    private Customer findCustomer(UUID id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Client introuvable : " + id));
    }

    private TaxGroup findTaxGroup(UUID id) {
        return taxGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Groupe TVA introuvable : " + id));
    }

    /** Retourne null si aucun identifiant n'est fourni (pas de précompte PSVB). */
    private WithholdingTaxGroup findWithholdingTaxGroup(UUID id) {
        if (id == null) {
            return null;
        }
        return withholdingTaxGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Groupe PSVB introuvable : " + id));
    }

    private InvoiceLine mapToInvoiceLine(InvoiceLineCreateDTOInInvoiceDTO dto, Invoice invoice) {
        InvoiceLine line = modelMapper.map(dto, InvoiceLine.class);
        line.setInvoice(invoice);

        if (dto.getItemId() != null) {
            Item item = itemRepository.findById(dto.getItemId()).orElse(null);
            if (item != null) {
                line.setItem(item);
                if (line.getVatRate() == null && item.getDefaultTaxGroup() != null) {
                    line.setVatRate(item.getDefaultTaxGroup().getVatRate());
                }
            }
        }

        if (line.getVatRate() == null && invoice.getTaxGroup() != null) {
            line.setVatRate(invoice.getTaxGroup().getVatRate());
        }

        if (line.getVatRate() == null) {
            log.warn("[InvoiceV1Service] Aucun taux de TVA fourni pour la ligne '{}' " +
                            "(itemCode={}, itemDesignation={}). " +
                            "Aucun defaultTaxGroup sur l'article, aucun taxGroup sur la facture.",
                    line.getLineNumber(), line.getItemCode(), line.getItemDesignation());
            throw new IllegalStateException(
                    "Aucun taux de TVA n'est renseigné pour la ligne " + line.getLineNumber() + ". " +
                            "Le taux de TVA est obligatoire pour chaque ligne de facture. " +
                            "Veuillez le renseigner via l'article, le groupe de taxe de la facture, " +
                            "ou manuellement dans le formulaire.");
        }

        return line;
    }

    private InvoiceLine mapToInvoiceLine(InvoiceLineUpdateDTO dto, Invoice invoice) {
        InvoiceLine line = modelMapper.map(dto, InvoiceLine.class);
        line.setInvoice(invoice);
        if (dto.getItemId() != null) {
            itemRepository.findById(dto.getItemId()).ifPresent(line::setItem);
        }
        if (line.getVatRate() == null && line.getItem() != null && line.getItem().getDefaultTaxGroup() != null) {
            line.setVatRate(line.getItem().getDefaultTaxGroup().getVatRate());
        }
        if (line.getVatRate() == null && invoice.getTaxGroup() != null) {
            line.setVatRate(invoice.getTaxGroup().getVatRate());
        }
        if (line.getVatRate() == null) {
            throw new IllegalStateException(
                    "Aucun taux de TVA n'est renseigné pour la ligne " + line.getLineNumber() + ". " +
                            "Le taux de TVA est obligatoire pour chaque ligne de facture.");
        }
        return line;
    }

    private Payment mapToPayment(InvoicePaymentCreateDTO dto, Invoice invoice) {
        Payment payment = modelMapper.map(dto, Payment.class);
        payment.setInvoice(invoice);
        return payment;
    }

    private CommentLine mapToCommentLine(InvoiceCommentLineCreateDTO dto, Invoice invoice) {
        CommentLine comment = modelMapper.map(dto, CommentLine.class);
        comment.setInvoice(invoice);
        return comment;
    }

    /**
     * Valide les montants de la facture selon les exigences réglementaires.
     *
     * @throws IllegalStateException si le total TTC ou un montant de ligne est <= 0
     *                               (message commençant par "Exigence" → intercepté
     *                               par le GlobalExceptionHandler → 422).
     */
    private void validateInvoiceAmounts(Invoice invoice) {
        if (invoice.getTotalTTC() == null || invoice.getTotalTTC().compareTo(BigDecimal.ZERO) <= 0) {
            log.warn("[InvoiceV1Service] Validation échouée : total TTC = {} (doit être strictement positif). " +
                            "invoiceNumber={}, linesCount={}",
                    invoice.getTotalTTC(),
                    invoice.getInvoiceNumber(),
                    invoice.getLines() != null ? invoice.getLines().size() : 0);
            throw new IllegalStateException(
                    "Exigence 2.24 : Le montant total TTC doit être strictement positif. " +
                            "Vérifiez les quantités et les prix unitaires des lignes.");
        }
        for (InvoiceLine line : invoice.getLines()) {
            if (line.getLineAmountTTC() == null || line.getLineAmountTTC().compareTo(BigDecimal.ZERO) <= 0) {
                log.warn("[InvoiceV1Service] Validation échouée : ligne #{} '{}' → montant TTC = {} " +
                                "(doit être strictement positif).",
                        line.getLineNumber(), line.getItemDesignation(), line.getLineAmountTTC());
                throw new IllegalStateException(
                        "Exigence 2.25 : Le montant TTC de la ligne " + line.getLineNumber() +
                                " ('" + line.getItemDesignation() + "') doit être strictement positif.");
            }
        }

        // Exigence 2.6 : chaque ligne identifie un article existant ; 2.19 : type d'article obligatoire
        for (InvoiceLine line : invoice.getLines()) {
            if (line.getItem() == null) {
                throw new IllegalStateException("Exigence 2.6 : la ligne " + line.getLineNumber()
                        + " doit référencer un article existant.");
            }
            if (line.getItemType() == null) {
                line.setItemType(line.getItem().getItemType());
            }
            if (line.getItemType() == null) {
                throw new IllegalStateException("Exigence 2.19 : le type d'article de la ligne "
                        + line.getLineNumber() + " est obligatoire.");
            }
        }

        // Exigences 2.28 et 2.29 : un avoir précise sa nature et la facture d'origine ;
        // pour une remise, ristourne ou rabais (RRR), la référence d'origine est « RRR ».
        if (invoice.getInvoiceType() == InvoiceType.FA || invoice.getInvoiceType() == InvoiceType.EA) {
            if (invoice.getAvoirNature() == null) {
                throw new IllegalStateException("Exigence 2.28 : la nature de la facture d'avoir est obligatoire.");
            }
            if (invoice.getAvoirNature() == AvoirNature.RRR) {
                invoice.setOriginalInvoiceNumber("RRR");
            } else if (invoice.getOriginalInvoiceNumber() == null || invoice.getOriginalInvoiceNumber().isBlank()) {
                throw new IllegalStateException("Exigence 2.28 : la référence de la facture d'origine est obligatoire "
                        + "pour un avoir (« RRR » uniquement pour une remise, ristourne ou rabais).");
            }
        }

        // Exigence 2.27 : lignes de commentaire, 8 au maximum, codes officiels A à H, sans doublon.
        if (invoice.getComments() != null) {
            if (invoice.getComments().size() > MAX_COMMENT_LINES) {
                throw new IllegalStateException("Exigence 2.27 : une facture ne peut pas dépasser "
                        + MAX_COMMENT_LINES + " lignes de commentaire.");
            }
            Set<String> seenCodes = new HashSet<>();
            for (CommentLine comment : invoice.getComments()) {
                String code = comment.getCode();
                if (code == null || !OFFICIAL_COMMENT_CODES.contains(code)) {
                    throw new IllegalStateException("Exigence 2.27 : code de commentaire invalide '"
                            + code + "' (codes admis : A à H).");
                }
                // Exigence 2.35 : le code doit être actif dans le tableau de paramétrage
                parameterTableService.assertActive(ParameterTableService.COMMENT_LINE, code, "ligne de commentaire");
                if (!seenCodes.add(code)) {
                    throw new IllegalStateException("Exigence 2.27 : code de commentaire en double '" + code + "'.");
                }
            }
        }

        // Exigence 2.35 : types de client, types d'article et nature d'avoir doivent être actifs
        if (invoice.getCustomer() != null && invoice.getCustomer().getCustomerType() != null) {
            parameterTableService.assertActive(ParameterTableService.CUSTOMER_TYPE,
                    invoice.getCustomer().getCustomerType().name(), "type de client");
        }
        if (invoice.getAvoirNature() != null) {
            parameterTableService.assertActive(ParameterTableService.AVOIR_NATURE,
                    invoice.getAvoirNature().name(), "nature de facture d'avoir");
        }
        for (InvoiceLine line : invoice.getLines()) {
            if (line.getItemType() != null) {
                parameterTableService.assertActive(ParameterTableService.ITEM_TYPE,
                        line.getItemType().name(), "type d'article");
            }
        }

        // Exigence 2.22 : le total de la facture doit être égal à la somme des montants par mode de paiement.
        // Contrôle appliqué dès qu'au moins un paiement est saisi.
        if (invoice.getPayments() != null && !invoice.getPayments().isEmpty()) {
            BigDecimal sumPayments = invoice.getPayments().stream()
                    .map(Payment::getAmount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (sumPayments.setScale(2, RoundingMode.HALF_UP)
                    .compareTo(invoice.getTotalTTC().setScale(2, RoundingMode.HALF_UP)) != 0) {
                throw new IllegalStateException(
                        "Exigence 2.22 : Le total de la facture (" + invoice.getTotalTTC()
                                + ") doit être égal à la somme des paiements (" + sumPayments + ").");
            }
        }
    }

    // ==================== MAPPING VERS DTO ====================

    public InvoiceResponseDTO mapToResponseDTO(Invoice invoice) {
        InvoiceResponseDTO dto = modelMapper.map(invoice, InvoiceResponseDTO.class);
        if (invoice.getTaxpayer() != null) {
            dto.setTaxpayer(modelMapper.map(invoice.getTaxpayer(), TaxpayerResponseDTO.class));
        }
        if (invoice.getPointOfSale() != null) {
            dto.setPointOfSale(modelMapper.map(invoice.getPointOfSale(), PointOfSaleResponseDTO.class));
        }
        if (invoice.getCustomer() != null) {
            dto.setCustomer(modelMapper.map(invoice.getCustomer(), CustomerResponseDTO.class));
        }
        if (invoice.getTaxGroup() != null) {
            dto.setTaxGroup(modelMapper.map(invoice.getTaxGroup(), TaxGroupResponseDTO.class));
        }
        if (invoice.getPsvbGroup() != null) {
            dto.setPsvbGroup(modelMapper.map(invoice.getPsvbGroup(), WithholdingTaxGroupResponseDTO.class));
        }
        if (invoice.getLines() != null) {
            dto.setLines(invoice.getLines().stream()
                    .map(line -> modelMapper.map(line, InvoiceLineResponseDTO.class))
                    .toList());
        }
        if (invoice.getPayments() != null) {
            dto.setPayments(invoice.getPayments().stream()
                    .map(payment -> modelMapper.map(payment, InvoicePaymentResponseDTO.class))
                    .toList());
        }
        if (invoice.getComments() != null) {
            dto.setComments(invoice.getComments().stream()
                    .map(comment -> modelMapper.map(comment, InvoiceCommentLineResponseDTO.class))
                    .toList());
        }
        return dto;
    }
}
