package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import java.math.BigDecimal;

/**
 * Entité gérant les Groupes de Prélèvement à la Source sur Vente de Biens (PSVB).
 * Référence directe aux exigences du Système de Facturation Électronique (SFE).
 */
@Entity
@Table(name = "sfe_psvb_groups")
@SQLDelete(sql = "UPDATE sfe_psvb_groups SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@SuperBuilder
public class WithholdingTaxGroup extends IdentifiableEntity {

    /** Nom descriptif du groupe (ex: "PSVB droit commun") */
    @Column(length = 100, nullable = false)
    private String name;

    /** Étiquette unique identifiant le groupe au niveau fiscal (A, B, C, D) */
    @Column(length = 10, nullable = false, unique = true)
    private String label;

    /** Taux applicable (ex: 2.00 pour 2%). Utilisé pour calculer le montant prélevé à la source. */
    @Column(name = "tax_rate", precision = 5, scale = 2, nullable = false)
    private BigDecimal taxRate;

    /** Commentaire ou observation sur l'application de ce groupe */
    @Column(length = 255)
    private String description;

    /**
     * Nettoyage des données et validations avant persistance.
     */
    @PrePersist @PreUpdate
    public void validateAndSanitize() {
        if (taxRate == null || taxRate.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("Le taux de PSVB doit être positif ou nul.");
        }
        // Sécurisation contre les failles XSS et normalisation
        this.name = Jsoup.clean(name != null ? name.trim() : "", Safelist.none());
        this.label = label != null ? label.trim().toUpperCase() : "";
    }
}
