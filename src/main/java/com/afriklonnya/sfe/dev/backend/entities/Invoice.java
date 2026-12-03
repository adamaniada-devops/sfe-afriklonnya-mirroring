package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.entities.embeddables.SecurityElements;
import com.afriklonnya.sfe.dev.backend.entities.embeddables.SystemInfo;
import com.afriklonnya.sfe.dev.backend.enums.AvoirNature;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceApprovalStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.PriceMode;
import com.fasterxml.jackson.annotation.JsonManagedReference;   // ⭐ AJOUT

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "sfe_invoices", indexes = {
    @Index(columnList = "invoice_number, year", unique = true),
    @Index(columnList = "issue_date_time"),
    @Index(columnList = "taxpayer_id"),
    @Index(columnList = "point_of_sale_id")
})
@SQLDelete(sql = "UPDATE sfe_invoices SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Invoice extends IdentifiableEntity {

    // --- IDENTIFICATION DE LA FACTURE ---
    @Column(name = "invoice_number", length = 50, nullable = false)
    private String invoiceNumber;

    @Column(nullable = false)
    private Integer year;

    @Enumerated(EnumType.STRING)
    @Column(name = "invoice_type", nullable = false, length = 2)
    private InvoiceType invoiceType;

    @Column(name = "is_duplicate", nullable = false)
    private boolean duplicate;

    @Column(name = "issue_date_time", nullable = false)
    private LocalDateTime issueDateTime;

    @Column(name = "operator_name")
    private String operatorName;

    // --- LIENS ORGANISATIONNELS ---
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", nullable = false)
    private Taxpayer taxpayer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "point_of_sale_id", nullable = false)
    private PointOfSale pointOfSale;

    // --- INFORMATIONS CLIENT ---
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    // --- MODE DE PRIX (HT ou TTC) - exigence 6.4 ---
    @Enumerated(EnumType.STRING)
    @Column(name = "price_mode", nullable = false, length = 3)
    private PriceMode priceMode;

    // --- LIGNES DE FACTURE (relation OneToMany) ---
    // ⭐ AJOUT : @JsonManagedReference("invoice-lines")
    @JsonManagedReference("invoice-lines")
    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<InvoiceLine> lines = new ArrayList<>();

    // --- COMMENTAIRES (relation OneToMany) ---
    // ⭐ AJOUT : @JsonManagedReference("invoice-comments")
    @JsonManagedReference("invoice-comments")
    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<CommentLine> comments = new ArrayList<>();

    // --- TOTAUX ---
    @Column(name = "total_ht", precision = 19, scale = 4)
    private BigDecimal totalHT;

    @Column(name = "total_vat", precision = 19, scale = 4)
    private BigDecimal totalVAT;

    @Column(name = "total_ttc", precision = 19, scale = 4)
    private BigDecimal totalTTC;

    @Column(name = "timbre_quittance", precision = 19, scale = 4)
    private BigDecimal timbreQuittance;

    @Column(name = "total_amount_in_words", length = 500)
    private String totalAmountInWords;

    // RÉSUMÉ TAXES (TVA) - devient nullable
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tax_group_id")
    private TaxGroup taxGroup;

    // RÉSUMÉ PSVB
    @ManyToOne(fetch = FetchType.LAZY)
    /** Groupe PSVB optionnel : null = aucun précompte applicable (montant PSVB = 0). */
    @JoinColumn(name = "psvb_group_id", nullable = true)
    private WithholdingTaxGroup psvbGroup;

    /** Montant du PSVB = total TTC × taux du groupe PSVB / 100, arrondi à 2 décimales (spec §6.10). */
    @Column(name = "psvb_amount", precision = 19, scale = 2)
    private BigDecimal psvbAmount;

    // --- ÉLÉMENTS DE SÉCURITÉ ---
    @Embedded
    private SecurityElements securityElements;

    // --- INFOS SYSTÈME ---
    @Embedded
    private SystemInfo systemInfo;

    // --- RÉFÉRENCE ORIGINAL (pour avoirs / duplicata) ---
    @Column(name = "original_invoice_number")
    private String originalInvoiceNumber;

    /** Référence du certificat d'exonération du client (groupes E, F, G : cas de test 15 à 17). */
    @Column(name = "exemption_certificate_reference", length = 100)
    private String exemptionCertificateReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "avoir_nature")
    private AvoirNature avoirNature;

    // --- ÉTAT DE LA FACTURE ---
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private InvoiceStatus status = InvoiceStatus.PENDING_SIGNATURE;

    // --- CIRCUIT MAKER / CHECKER / CERTIFIER ---
    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", length = 30)
    private InvoiceApprovalStatus approvalStatus;

    /** Maker : utilisateur qui a initialisé la facture. */
    @Column(name = "initiated_by", length = 100)
    private String initiatedBy;

    @Column(name = "initiated_at")
    private Instant initiatedAt;

    /** Checker : utilisateur qui a validé la facture (distinct du maker). */
    @Column(name = "validated_by", length = 100)
    private String validatedBy;

    @Column(name = "validated_at")
    private Instant validatedAt;

    /** Checker : utilisateur qui a rejeté la facture, renvoyée au maker. */
    @Column(name = "rejected_by", length = 100)
    private String rejectedBy;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    /** Certifier : utilisateur qui a certifié la facture auprès du MCF. */
    @Column(name = "certified_by", length = 100)
    private String certifiedBy;

    // --- PAIEMENTS (relation OneToMany) ---
    // ⭐ AJOUT : @JsonManagedReference("invoice-payments")
    @JsonManagedReference("invoice-payments")
    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Payment> payments = new ArrayList<>();

    // --- VALIDATION ---
    @PrePersist
    @PreUpdate
    public void validate() {
        if (invoiceNumber == null || invoiceNumber.isBlank()) {
            throw new IllegalStateException("Le numéro de facture est obligatoire.");
        }
        if (invoiceType == null) {
            throw new IllegalStateException("Le type de facture est obligatoire.");
        }
        if (priceMode == null) {
            throw new IllegalStateException("Le mode de prix (HT ou TTC) est obligatoire.");
        }
        if (issueDateTime == null) {
            this.issueDateTime = LocalDateTime.now();
        }
    }
}
