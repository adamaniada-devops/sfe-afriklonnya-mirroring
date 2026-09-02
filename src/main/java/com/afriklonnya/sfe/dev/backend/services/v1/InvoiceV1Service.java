package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.customer.CustomerResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceDTO.*;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceLineDTO.InvoiceLineResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceLineDTO.InvoiceLineUpdateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pointofsale.PointOfSaleResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.taxgroup.TaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.TaxpayerDTO.TaxpayerResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.withholdingtaxgroup.WithholdingTaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import com.afriklonnya.sfe.dev.backend.services.InvoiceCalculationService;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceV1Service {

    private static final String INVOICE_NOT_FOUND = "Invoice not found with id: ";

    private final ItemRepository itemRepository;
    private final InvoiceRepository invoiceRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final PointOfSaleRepository pointOfSaleRepository;
    private final CustomerRepository customerRepository;
    private final TaxGroupRepository taxGroupRepository;
    private final WithholdingTaxGroupRepository withholdingTaxGroupRepository;
    private final InvoiceLineRepository invoiceLineRepository;
    private final PaymentRepository paymentRepository;
    private final CommentLineRepository commentLineRepository;
    private final InvoiceCalculationService calculationService;
    private final StockMovementV1Service stockMovementService;

    private final ModelMapper modelMapper;
    private final ElectronicJournalV1Service journalService;
    private final UserUtils userUtils;

    @PersistenceContext
    private EntityManager entityManager;

    // ==================== MÉTHODES UTILITAIRES POUR LE STOCK ====================

    /**
     * Vérifie si l'article est un bien physique (impacte le stock).
     * Les services (LOCSER, IMPSER) n'affectent pas le stock.
     */
    private boolean isPhysicalGood(Item item) {
        if (item == null) return false;
        ItemType type = item.getItemType();
        return type == ItemType.LOCBIE || type == ItemType.IMPBIE;
    }

    /**
     * Applique l'impact d'une liste de lignes sur le stock.
     * Pour une vente : on retire du stock.
     * Pour un avoir : on ajoute au stock (retour).
     */
    private void applyStockImpact(List<InvoiceLine> lines, InvoiceType invoiceType, String invoiceNumber) {
        boolean isAvoir = invoiceType == InvoiceType.FA || invoiceType == InvoiceType.EA;

        for (InvoiceLine line : lines) {
            if (!isPhysicalGood(line.getItem())) continue;

            if (isAvoir) {
                // Avoir = retour marchandise → on ajoute au stock
                stockMovementService.addStock(
                        line.getItem().getId(),
                        line.getQuantity(),
                        invoiceNumber,
                        "Avoir client - Type: " + invoiceType.getCode()
                );
                log.debug("Stock AJOUTÉ pour l'article {} (avoir) : {} unités", line.getItem().getItemCode(), line.getQuantity());
            } else {
                // Vente classique → on retire du stock
                // Vérification préalable de la disponibilité (sauf si déjà fait ailleurs)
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

    /**
     * Annule l'impact d'une liste de lignes sur le stock (opération inverse).
     * Utile lors de la suppression ou du remplacement de lignes.
     */
    private void revertStockImpact(List<InvoiceLine> lines, InvoiceType invoiceType, String invoiceNumber) {
        boolean isAvoir = invoiceType == InvoiceType.FA || invoiceType == InvoiceType.EA;

        for (InvoiceLine line : lines) {
            if (!isPhysicalGood(line.getItem())) continue;

            if (isAvoir) {
                // L'impact original était d'ajouter → on annule en retirant
                stockMovementService.removeStock(
                        line.getItem().getId(),
                        line.getQuantity(),
                        invoiceNumber
                );
                log.debug("ANNULATION : Stock RETIRÉ pour l'article {} (annulation d'avoir)", line.getItem().getItemCode());
            } else {
                // L'impact original était de retirer → on annule en ajoutant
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

    /**
     * Annule l'impact d'une facture entière sur le stock.
     */
    private void revertStockImpact(Invoice invoice) {
        if (invoice.getLines() == null || invoice.getLines().isEmpty()) return;
        revertStockImpact(invoice.getLines(), invoice.getInvoiceType(), invoice.getInvoiceNumber());
    }

    // ==================== CREATE ====================

    @Transactional
    public InvoiceResponseDTO createInvoice(InvoiceCreateDTO createDTO) {
        // 1. Récupérer l'ID du contribuable de l'utilisateur connecté
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté");
        }

        // 2. Récupérer le point de vente par défaut
        PointOfSale pointOfSale = getDefaultPointOfSaleForTaxpayer(taxpayerId);

        // 3. Récupérer les entités liées
        Taxpayer taxpayer = findTaxpayer(taxpayerId);
        Customer customer = findCustomer(createDTO.getCustomerId());
        WithholdingTaxGroup psvbGroup = findWithholdingTaxGroup(createDTO.getPsvbGroupId());
        TaxGroup taxGroup = createDTO.getTaxGroupId() != null ? findTaxGroup(createDTO.getTaxGroupId()) : null;

        // 4. Création de l'en-tête
        final Invoice invoice;
        if (createDTO.isDuplicate()) {
            invoice = createDuplicateHeader(createDTO, taxpayer, pointOfSale, customer, taxGroup, psvbGroup);
        } else {
            invoice = createNewInvoiceHeader(createDTO, taxpayer, pointOfSale, customer, taxGroup, psvbGroup);
        }

        // 5. Ajout des lignes, paiements et commentaires
        List<InvoiceLine> savedLines = new ArrayList<>();
        if (createDTO.getLines() != null && !createDTO.getLines().isEmpty()) {
            List<InvoiceLine> lines = createDTO.getLines().stream()
                    .map(lineDTO -> mapToInvoiceLine(lineDTO, invoice))
                    .collect(Collectors.toList());
            savedLines = invoiceLineRepository.saveAll(lines);
            invoice.setLines(savedLines);
        }
        if (createDTO.getPayments() != null && !createDTO.getPayments().isEmpty()) {
            List<Payment> payments = createDTO.getPayments().stream()
                    .map(payDTO -> mapToPayment(payDTO, invoice))
                    .collect(Collectors.toList());
            payments = paymentRepository.saveAll(payments);
            invoice.setPayments(payments);
        }
        if (createDTO.getComments() != null && !createDTO.getComments().isEmpty()) {
            List<CommentLine> comments = createDTO.getComments().stream()
                    .map(comDTO -> mapToCommentLine(comDTO, invoice))
                    .collect(Collectors.toList());
            comments = commentLineRepository.saveAll(comments);
            invoice.setComments(comments);
        }

        // ==================== GESTION DU STOCK ====================
        // On applique l'impact des lignes sur le stock (retrait pour vente, ajout pour avoir)
        if (!savedLines.isEmpty()) {
            applyStockImpact(savedLines, invoice.getInvoiceType(), invoice.getInvoiceNumber());
        }

        // 6. Calcul des montants avec arrondis et gestion HT/TTC
        Invoice calculatedInvoice = calculationService.calculateInvoice(invoice);

        // 7. Validation des montants (exigences 2.24, 2.25)
        validateInvoiceAmounts(calculatedInvoice);

        // 8. Sauvegarde finale
        Invoice savedInvoice = invoiceRepository.save(calculatedInvoice);

        // ==================== JOURNALISATION (création) ====================
        String userId = userUtils.getCurrentUserUsername();
        String clientIp = userUtils.getCurrentUserIp();

        journalService.logEventAsync(ElectronicJournalDTO.EventContext.builder()
                .userId(userId != null ? userId : "system")
                .eventType("CREATE_INVOICE")
                .entityType("INVOICE")
                .entityId(savedInvoice.getId())
                .snapshot(savedInvoice)
                .invoiceNumber(savedInvoice.getInvoiceNumber())
                .securityHash(null)
                .sourceIp(clientIp != null ? clientIp : "unknown")
                .additionalInfo("Facture créée en brouillon (PENDING_SIGNATURE)")
                .build());

        return mapToResponseDTO(savedInvoice);
    }

    private Invoice createNewInvoiceHeader(InvoiceCreateDTO dto,
                                        Taxpayer taxpayer,
                                        PointOfSale pointOfSale,
                                        Customer customer,
                                        TaxGroup taxGroup,
                                        WithholdingTaxGroup psvbGroup) {
        // Verrou transactionnel sur le couple (type, année)
        String lockKey = dto.getInvoiceType().getCode() + "_" + dto.getYear();
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(:key))")
                .setParameter("key", lockKey)
                .getSingleResult();

        String number = computeNextInvoiceNumber(dto.getInvoiceType(), dto.getYear());
        Invoice invoice = buildBaseInvoice(dto, taxpayer, pointOfSale, customer, taxGroup, psvbGroup);
        invoice.setInvoiceNumber(number);
        return invoiceRepository.save(invoice);
    }

    private Invoice createDuplicateHeader(InvoiceCreateDTO dto,
                                          Taxpayer taxpayer,
                                          PointOfSale pointOfSale,
                                          Customer customer,
                                          TaxGroup taxGroup,
                                          WithholdingTaxGroup psvbGroup) {
        String originalNumber = dto.getOriginalInvoiceNumber();
        if (originalNumber == null || originalNumber.isBlank()) {
            throw new IllegalArgumentException("Le numéro de la facture originale est obligatoire pour un duplicata");
        }
        Invoice original = invoiceRepository
                .findByInvoiceNumberAndYear(originalNumber, dto.getYear())
                .orElseThrow(() -> new EntityNotFoundException("Facture originale introuvable : " + originalNumber));

        Invoice invoice = buildBaseInvoice(dto, taxpayer, pointOfSale, customer, taxGroup, psvbGroup);
        invoice.setInvoiceNumber(original.getInvoiceNumber());
        invoice.setYear(original.getYear());
        return invoiceRepository.save(invoice);
    }

    private Invoice buildBaseInvoice(InvoiceCreateDTO dto,
                                     Taxpayer taxpayer,
                                     PointOfSale pointOfSale,
                                     Customer customer,
                                     TaxGroup taxGroup,
                                     WithholdingTaxGroup psvbGroup) {
        Invoice invoice = modelMapper.map(dto, Invoice.class);

        // Opérateur
        String operatorFullName = userUtils.getCurrentUserFullName();
        if (operatorFullName != null) {
            invoice.setOperatorName(operatorFullName);
        }

        // Associations
        invoice.setTaxpayer(taxpayer);
        invoice.setPointOfSale(pointOfSale);
        invoice.setCustomer(customer);
        invoice.setPsvbGroup(psvbGroup);
        if (taxGroup != null) {
            invoice.setTaxGroup(taxGroup);
        }

        // Dates et statut par défaut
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
        Optional<Invoice> lastInvoice = invoiceRepository
                .findTopByInvoiceTypeAndYearOrderByInvoiceNumberDesc(type, year);

        int nextSeq = 1;
        if (lastInvoice.isPresent()) {
            String lastNumber = lastInvoice.get().getInvoiceNumber();
            String seqPart = lastNumber.substring(lastNumber.lastIndexOf('-') + 1);
            nextSeq = Integer.parseInt(seqPart) + 1;
        }
        return prefix + String.format("%06d", nextSeq);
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

    @Transactional
    public InvoiceResponseDTO updateInvoice(InvoiceUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "InvoiceUpdateDTO cannot be null");
        UUID invoiceId = Objects.requireNonNull(updateDTO.getId(), "Invoice ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        Invoice existing = findInvoiceById(invoiceId);

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "Invoice with id " + invoiceId + " has been modified. Current version: " +
                            existing.getVersion() + ", sent version: " + version);
        }

        boolean hasChanges = false;

        // Le type de facture ne peut pas être modifié (politique métier)
        if (updateDTO.getInvoiceType() != null && !updateDTO.getInvoiceType().equals(existing.getInvoiceType())) {
            // On ignore silencieusement
        }

        // --- Mise à jour des champs simples ---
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
        if (updateDTO.getAvoirNature() != null) {
            existing.setAvoirNature(updateDTO.getAvoirNature());
            hasChanges = true;
        }
        if (updateDTO.getStatus() != null) {
            existing.setStatus(updateDTO.getStatus());
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        // --- Associations ---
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

        // ==================== GESTION DES COLLECTIONS AVEC STOCK ====================

        // --- Lignes (remplacement complet) ---
        if (updateDTO.getLines() != null) {
            List<InvoiceLine> oldLines = new ArrayList<>(existing.getLines());

            // 1. Annuler l'impact stock des anciennes lignes (AVANT suppression)
            if (!oldLines.isEmpty()) {
                revertStockImpact(oldLines, existing.getInvoiceType(), existing.getInvoiceNumber());
                // Suppression logique des anciennes lignes
                List<UUID> oldIds = oldLines.stream().map(InvoiceLine::getId).collect(Collectors.toList());
                invoiceLineRepository.softDeleteAllById(oldIds);
            }

            // 2. Créer et sauvegarder les nouvelles lignes
            List<InvoiceLine> newLines = updateDTO.getLines().stream()
                    .map(lineDTO -> mapToInvoiceLine(lineDTO, existing))
                    .collect(Collectors.toList());
            newLines = invoiceLineRepository.saveAll(newLines);
            existing.setLines(newLines);

            // 3. Appliquer l'impact stock des nouvelles lignes
            if (!newLines.isEmpty()) {
                applyStockImpact(newLines, existing.getInvoiceType(), existing.getInvoiceNumber());
            }

            hasChanges = true;
        }

        // --- Paiements (remplacement) ---
        if (updateDTO.getPayments() != null) {
            if (!existing.getPayments().isEmpty()) {
                paymentRepository.softDeleteAllById(
                        existing.getPayments().stream().map(Payment::getId).collect(Collectors.toList()));
            }
            List<Payment> newPayments = updateDTO.getPayments().stream()
                    .map(payDTO -> mapToPayment(payDTO, existing))
                    .collect(Collectors.toList());
            newPayments = paymentRepository.saveAll(newPayments);
            existing.setPayments(newPayments);
            hasChanges = true;
        }

        // --- Commentaires (remplacement) ---
        if (updateDTO.getComments() != null) {
            if (!existing.getComments().isEmpty()) {
                commentLineRepository.softDeleteAllById(
                        existing.getComments().stream().map(CommentLine::getId).collect(Collectors.toList()));
            }
            List<CommentLine> newComments = updateDTO.getComments().stream()
                    .map(comDTO -> mapToCommentLine(comDTO, existing))
                    .collect(Collectors.toList());
            newComments = commentLineRepository.saveAll(newComments);
            existing.setComments(newComments);
            hasChanges = true;
        }

        // --- Sauvegarde et recalcul si modifications ---
        Invoice invoiceToReturn = existing;

        if (hasChanges) {
            // Recalcul complet des montants avec arrondis (exigences 6.1 à 6.10)
            Invoice recalculated = calculationService.calculateInvoice(existing);
            validateInvoiceAmounts(recalculated);
            invoiceToReturn = invoiceRepository.save(recalculated);
        }

        return mapToResponseDTO(invoiceToReturn);
    }

    // ==================== DELETE ====================

    @Transactional
    public void deleteInvoice(UUID id) {
        Invoice invoice = findInvoiceById(id);

        // 1. Annuler l'impact stock de toutes les lignes de la facture
        revertStockImpact(invoice);

        // 2. Suppression logique de la facture
        invoice.setDeleted(true);
        invoiceRepository.save(invoice);
    }

    @Transactional
    public void deleteInvoicesInBulk(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) return;

        // 1. Récupérer toutes les factures
        List<Invoice> invoices = invoiceRepository.findAllById(ids);

        // 2. Annuler l'impact stock de chaque facture
        for (Invoice invoice : invoices) {
            revertStockImpact(invoice);
        }

        // 3. Suppression logique en masse
        invoiceRepository.softDeleteAllById(ids);
    }

    // ==================== HELPERS ====================

    private PointOfSale getDefaultPointOfSaleForTaxpayer(UUID taxpayerId) {
        List<PointOfSale> pointsOfSale = pointOfSaleRepository.findByTaxpayerIdAndDeletedFalse(taxpayerId);
        if (pointsOfSale.isEmpty()) {
            throw new IllegalStateException("Aucun point de vente trouvé pour le contribuable. Veuillez créer un point de vente avant de créer une facture.");
        }
        return pointsOfSale.get(0);
    }

    public Invoice findInvoiceById(UUID id) {
        return invoiceRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(INVOICE_NOT_FOUND + id));
    }

    private Taxpayer findTaxpayer(UUID id) {
        return taxpayerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Taxpayer not found: " + id));
    }

    private Customer findCustomer(UUID id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Customer not found: " + id));
    }

    private TaxGroup findTaxGroup(UUID id) {
        return taxGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("TaxGroup not found: " + id));
    }

    private WithholdingTaxGroup findWithholdingTaxGroup(UUID id) {
        return withholdingTaxGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("WithholdingTaxGroup not found: " + id));
    }

    /**
     * Mappe un DTO de création de ligne vers une entité InvoiceLine,
     * en récupérant le taux de TVA depuis l'article ou le groupe de taxe si non fourni.
     */
    private InvoiceLine mapToInvoiceLine(InvoiceLineCreateDTOInInvoiceDTO dto, Invoice invoice) {
        InvoiceLine line = modelMapper.map(dto, InvoiceLine.class);
        line.setInvoice(invoice);

        // Si un item est référencé, on peut en extraire le taux de TVA par défaut
        if (dto.getItemId() != null) {
            Item item = itemRepository.findById(dto.getItemId()).orElse(null);
            if (item != null) {
                line.setItem(item);
                // Si le taux de TVA n'est pas fourni, on le prend depuis l'article
                if (line.getVatRate() == null && item.getDefaultTaxGroup() != null) {
                    line.setVatRate(item.getDefaultTaxGroup().getVatRate());
                }
            }
        }

        // Si le taux de TVA est toujours null, on prend celui du groupe de taxe de la facture
        if (line.getVatRate() == null && invoice.getTaxGroup() != null) {
            line.setVatRate(invoice.getTaxGroup().getVatRate());
        }

        // Si toujours null, on lève une exception
        if (line.getVatRate() == null) {
            throw new IllegalStateException("Le taux de TVA est obligatoire pour chaque ligne de facture. " +
                    "Veuillez fournir un taux via le DTO, l'article ou le groupe de taxe de la facture.");
        }

        return line;
    }

    private InvoiceLine mapToInvoiceLine(InvoiceLineUpdateDTO dto, Invoice invoice) {
        InvoiceLine line = modelMapper.map(dto, InvoiceLine.class);
        line.setInvoice(invoice);
        if (dto.getItemId() != null) {
            itemRepository.findById(dto.getItemId()).ifPresent(line::setItem);
        }
        // Même logique pour le taux de TVA si nécessaire
        if (line.getVatRate() == null && line.getItem() != null && line.getItem().getDefaultTaxGroup() != null) {
            line.setVatRate(line.getItem().getDefaultTaxGroup().getVatRate());
        }
        if (line.getVatRate() == null && invoice.getTaxGroup() != null) {
            line.setVatRate(invoice.getTaxGroup().getVatRate());
        }
        if (line.getVatRate() == null) {
            throw new IllegalStateException("Le taux de TVA est obligatoire pour chaque ligne de facture.");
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
     * Validation des montants conformément aux exigences 2.24 et 2.25.
     */
    private void validateInvoiceAmounts(Invoice invoice) {
        if (invoice.getTotalTTC() == null || invoice.getTotalTTC().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("Exigence 2.24 : Le montant total TTC doit être strictement positif.");
        }
        for (InvoiceLine line : invoice.getLines()) {
            if (line.getLineAmountTTC() == null || line.getLineAmountTTC().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalStateException(
                    "Exigence 2.25 : Le montant TTC de la ligne " + line.getLineNumber() +
                    " doit être strictement positif."
                );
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
