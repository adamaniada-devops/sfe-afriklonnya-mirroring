package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;           // Correction : Safelist au lieu de Safelite
import java.math.BigDecimal;

@Entity
@Table(name = "sfe_items", indexes = {
    @Index(columnList = "item_code"),
    @Index(columnList = "designation"),
    @Index(columnList = "taxpayer_id")
})
@SQLDelete(sql = "UPDATE sfe_items SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@SuperBuilder
public class Item extends IdentifiableEntity {

    @Column(name = "item_code", length = 50, unique = true, nullable = false)
    private String itemCode;

    @Column(length = 255, nullable = false)
    private String designation;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false)
    private ItemType itemType;

    @Column(length = 20)
    private String unitOfMeasure;

    @Column(precision = 19, scale = 4, nullable = false)
    private BigDecimal unitPriceHT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tax_group_id")
    private TaxGroup defaultTaxGroup;

    // PSVB supprimé – taxe globale sur la facture

    @Column(precision = 19, scale = 4)
    private BigDecimal defaultSpecificTax;

    @Column(precision = 19, scale = 4, nullable = false)
    private BigDecimal stockQuantity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", referencedColumnName = "id", nullable = false)
    private Taxpayer taxpayer;

    @PrePersist
    @PreUpdate
    public void validateAndSanitize() {
        if (itemCode == null || itemCode.isBlank()) {
            throw new IllegalStateException("Le code article est requis.");
        }

        // Nettoyage de la désignation avec Jsoup (Safelist.none() supprime tout HTML)
        this.designation = Jsoup.clean(designation != null ? designation.trim() : "", Safelist.none());
        this.itemCode = itemCode.trim().toUpperCase();

        if (unitPriceHT == null) {
            this.unitPriceHT = BigDecimal.ZERO;
        }
        if (stockQuantity == null) {
            this.stockQuantity = BigDecimal.ZERO;
        }
    }
}
