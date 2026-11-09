package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.entities.Invoice;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceApprovalStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.enums.NotificationType;
import com.afriklonnya.sfe.dev.backend.repositories.InvoiceRepository;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;
import com.afriklonnya.sfe.dev.backend.utils.IpUtils;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Circuit maker / checker / certifier des factures (y compris les avoirs FA / EA).
 * <ul>
 *   <li><b>Maker</b> : initialise la facture ({@code SFE_INVOICE_CREATE}) — statut PENDING_VALIDATION.</li>
 *   <li><b>Checker</b> : corrige éventuellement puis valide ou rejette ({@code SFE_INVOICE_VALIDATE}).
 *       Il ne peut pas valider ni rejeter sa propre facture.</li>
 *   <li><b>Certifier</b> : certifie auprès du MCF ({@code SFE_INVOICE_CERTIFY}) une facture VALIDATED.
 *       Il doit être distinct du maker et du checker.</li>
 * </ul>
 * Les notifications WebSocket informent chaque acteur de l'étape suivante.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceApprovalService {

    public static final String PERM_VALIDATE = "SFE_INVOICE_VALIDATE";
    public static final String PERM_CERTIFY = "SFE_INVOICE_CERTIFY";

    private final InvoiceRepository invoiceRepository;
    private final UserRepository userRepository;
    private final NotificationV1Service notificationService;
    private final ElectronicJournalV1Service journalService;
    private final UserUtils userUtils;

    /**
     * Dérogation à la séparation des tâches (désactivée par défaut).
     * Si {@code true}, le maker ou le checker d'une facture peut la certifier. Chaque certification
     * faite dans ce cas est journalisée (événement DEROGATION_SEPARATION_TACHES).
     */
    @Value("${sfe.invoice.allow-self-certification:false}")
    private boolean allowSelfCertification;

    public boolean isSelfCertificationAllowed() {
        return allowSelfCertification;
    }

    /** Vrai si le certifier est aussi le maker ou le checker de la facture. */
    public boolean isSeparationDerogation(Invoice invoice, String certifier) {
        return certifier != null
                && (certifier.equals(invoice.getInitiatedBy()) || certifier.equals(invoice.getValidatedBy()));
    }

    /** Statut effectif : les factures antérieures au circuit (null) sont considérées en attente de validation. */
    public static InvoiceApprovalStatus effectiveStatus(Invoice invoice) {
        InvoiceApprovalStatus s = invoice.getApprovalStatus();
        return s == null ? InvoiceApprovalStatus.PENDING_VALIDATION : s;
    }

    /** Appelé après la création (maker) : prépare la validation et prévient les checkers. */
    @Transactional
    public void onInvoiceInitiated(Invoice invoice) {
        String maker = invoice.getInitiatedBy();
        notificationService.notifyPermissionHolders(
                invoice.getTaxpayer().getId(), PERM_VALIDATE, maker, invoice.getTaxpayer(),
                NotificationType.INVOICE_PENDING_VALIDATION,
                "Facture à valider",
                "La facture " + invoice.getInvoiceNumber() + " initialisée par " + maker
                        + " attend votre validation.",
                invoice.getId());
    }

    /** Checker : valide la facture. */
    @Transactional
    public Invoice validate(UUID invoiceId) {
        Invoice invoice = findInvoice(invoiceId);
        String checker = currentUser();
        assertChecker(invoice, checker);

        if (effectiveStatus(invoice) != InvoiceApprovalStatus.PENDING_VALIDATION) {
            throw new IllegalStateException("Seule une facture en attente de validation peut être validée. Statut : "
                    + effectiveStatus(invoice));
        }
        if (invoice.getStatus() != InvoiceStatus.PENDING_SIGNATURE) {
            throw new IllegalStateException("La facture n'est plus en attente de signature (statut : "
                    + invoice.getStatus() + ").");
        }

        invoice.setApprovalStatus(InvoiceApprovalStatus.VALIDATED);
        invoice.setValidatedBy(checker);
        invoice.setValidatedAt(Instant.now());
        invoice = invoiceRepository.save(invoice);

        notificationService.notifyPermissionHolders(
                invoice.getTaxpayer().getId(), PERM_CERTIFY, checker, invoice.getTaxpayer(),
                NotificationType.INVOICE_PENDING_CERTIFICATION,
                "Facture à certifier",
                "La facture " + invoice.getInvoiceNumber() + " validée par " + checker
                        + " attend votre certification.",
                invoice.getId());

        journal(invoice, "VALIDATE_INVOICE", "Facture validée par le checker " + checker);
        return invoice;
    }

    /** Checker : rejette la facture avec un motif, renvoyée au maker. */
    @Transactional
    public Invoice reject(UUID invoiceId, String reason) {
        Invoice invoice = findInvoice(invoiceId);
        String checker = currentUser();
        assertChecker(invoice, checker);

        if (effectiveStatus(invoice) != InvoiceApprovalStatus.PENDING_VALIDATION) {
            throw new IllegalStateException("Seule une facture en attente de validation peut être rejetée.");
        }

        invoice.setApprovalStatus(InvoiceApprovalStatus.REJECTED);
        invoice.setRejectedBy(checker);
        invoice.setRejectedAt(Instant.now());
        invoice.setRejectionReason(reason.trim());
        invoice = invoiceRepository.save(invoice);

        notifyMaker(invoice, NotificationType.INVOICE_REJECTED, "Facture rejetée",
                "La facture " + invoice.getInvoiceNumber() + " a été rejetée par " + checker
                        + " : " + reason.trim());

        journal(invoice, "REJECT_INVOICE", "Facture rejetée par " + checker + " : " + reason.trim());
        return invoice;
    }

    /** Maker : renvoie une facture rejetée ou corrigée à la validation. */
    @Transactional
    public Invoice submit(UUID invoiceId) {
        Invoice invoice = findInvoice(invoiceId);
        String maker = currentUser();
        if (invoice.getInitiatedBy() != null && !invoice.getInitiatedBy().equals(maker)) {
            throw new IllegalStateException("Seul le maker (" + invoice.getInitiatedBy()
                    + ") peut soumettre à nouveau cette facture.");
        }
        if (effectiveStatus(invoice) == InvoiceApprovalStatus.PENDING_VALIDATION) {
            throw new IllegalStateException("La facture est déjà en attente de validation.");
        }
        if (effectiveStatus(invoice) == InvoiceApprovalStatus.VALIDATED) {
            throw new IllegalStateException("La facture est déjà validée et attend la certification.");
        }

        invoice.setApprovalStatus(InvoiceApprovalStatus.PENDING_VALIDATION);
        invoice = invoiceRepository.save(invoice);

        onInvoiceInitiated(invoice);
        journal(invoice, "SUBMIT_INVOICE", "Facture soumise à nouveau à la validation");
        return invoice;
    }

    /**
     * Appelé avant toute certification MCF. Lève une exception si le circuit n'est pas respecté.
     */
    public void assertCertifiable(Invoice invoice, String certifier) {
        if (effectiveStatus(invoice) != InvoiceApprovalStatus.VALIDATED) {
            throw new IllegalStateException("Exigence maker/checker/certifier : la facture "
                    + invoice.getInvoiceNumber() + " doit être validée par un checker avant certification.");
        }
        if (isSeparationDerogation(invoice, certifier) && !allowSelfCertification) {
            if (certifier.equals(invoice.getInitiatedBy())) {
                throw new IllegalStateException("Séparation des tâches : le certifier ne peut pas être le maker de la facture.");
            }
            throw new IllegalStateException("Séparation des tâches : le certifier ne peut pas être le checker de la facture.");
        }
    }

    /** Après certification : prévient le maker et le checker. */
    @Transactional
    public void onInvoiceCertified(Invoice invoice, String certifier) {
        String message = "La facture " + invoice.getInvoiceNumber() + " a été certifiée par " + certifier + ".";
        notifyMaker(invoice, NotificationType.INVOICE_CERTIFIED, "Facture certifiée", message);
        if (invoice.getValidatedBy() != null && !invoice.getValidatedBy().equals(invoice.getInitiatedBy())) {
            userRepository.findByUsername(invoice.getValidatedBy()).ifPresent(checker ->
                    notificationService.notifyUser(checker, invoice.getTaxpayer(),
                            NotificationType.INVOICE_CERTIFIED, "Facture certifiée", message,
                            invoice.getId(), "INVOICE_CERTIFIED:" + invoice.getId()));
        }
    }

    /**
     * Toute modification de contenu après validation annule la validation :
     * le checker doit valider à nouveau la version corrigée.
     */
    public void resetValidationIfValidated(Invoice invoice) {
        if (effectiveStatus(invoice) == InvoiceApprovalStatus.VALIDATED) {
            invoice.setApprovalStatus(InvoiceApprovalStatus.PENDING_VALIDATION);
            invoice.setValidatedBy(null);
            invoice.setValidatedAt(null);
        }
    }

    // ───────────────────────── helpers ─────────────────────────

    private void assertChecker(Invoice invoice, String checker) {
        if (checker != null && checker.equals(invoice.getInitiatedBy())) {
            throw new IllegalStateException("Séparation des tâches : le checker ne peut pas valider ou rejeter "
                    + "une facture qu'il a initialisée.");
        }
    }

    private void notifyMaker(Invoice invoice, NotificationType type, String title, String message) {
        if (invoice.getInitiatedBy() == null) {
            return;
        }
        Optional<User> maker = userRepository.findByUsername(invoice.getInitiatedBy());
        maker.ifPresent(u -> notificationService.notifyUser(u, invoice.getTaxpayer(), type, title, message,
                invoice.getId(), null));
    }

    private Invoice findInvoice(UUID id) {
        return invoiceRepository.findById(Objects.requireNonNull(id, "ID de facture requis"))
                .orElseThrow(() -> new EntityNotFoundException("Invoice not found : " + id));
    }

    private String currentUser() {
        String username = userUtils.getCurrentUserUsername();
        if (username == null) {
            throw new IllegalStateException("Aucun utilisateur authentifié.");
        }
        return username;
    }

    private void journal(Invoice invoice, String eventType, String info) {
        String userId = userUtils.getCurrentUserUsername();
        journalService.logEvent(ElectronicJournalDTO.EventContext.builder()
                .userId(userId != null ? userId : "system")
                .eventType(eventType)
                .entityType("INVOICE")
                .entityId(invoice.getId())
                .snapshot(invoice)
                .invoiceNumber(invoice.getInvoiceNumber())
                .sourceIp(IpUtils.getClientIp())
                .additionalInfo(info)
                .build());
    }
}
