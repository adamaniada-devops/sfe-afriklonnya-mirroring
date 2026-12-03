package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.fasterxml.jackson.annotation.JsonBackReference;   // ⭐ AJOUT (remplace JsonIgnore)
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.NotFound;
import org.hibernate.annotations.NotFoundAction;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import java.math.BigDecimal;

@Entity
@Table(name = "sfe_invoice_lines")
@SQLDelete(sql = "UPDATE sfe_invoice_lines SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@SuperBuilder
public class InvoiceLine extends IdentifiableEntity {

    @Column(nullable = false)
    private Integer lineNumber;

    @Column(nullable = false)
    private String itemCode;

    @Column(nullable = false)
    private String itemDesignation;

    @Enumerated(EnumType.STRING)
    private ItemType itemType;

    @Column(precision = 19, scale = 4, nullable = false)
    private BigDecimal quantity;

    @Column(precision = 19, scale = 4, nullable = false)
    private BigDecimal unitPriceHT;

    @Column(precision = 19, scale = 4)
    private BigDecimal discountAmount;

    // TVA
    @Column(precision = 5, scale = 2)
    private BigDecimal vatRate;

    @Column(precision = 19, scale = 4)
    private BigDecimal vatAmount;

    // Taxe spécifique (accises, etc.)
    @Column(precision = 19, scale = 4)
    private BigDecimal specificTax;

    // Résultats calculs
    @Column(precision = 19, scale = 4, nullable = false)
    private BigDecimal lineAmountHT;

    @Column(precision = 19, scale = 4, nullable = false)
    private BigDecimal lineAmountTTC;

    // Relations
    /**
     * Article d'origine. Peut être supprimé logiquement après facturation : la ligne garde
     * itemCode / itemDesignation en copie, donc une référence absente n'est pas bloquante (null).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id")
    @NotFound(action = NotFoundAction.IGNORE)
    private Item item;

    // ⭐ CORRECTIF : @JsonIgnore remplacé par @JsonBackReference("invoice-lines")
    //    — apparié avec @JsonManagedReference("invoice-lines") sur Invoice.lines
    @JsonBackReference("invoice-lines")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @PrePersist
    @PreUpdate
    public void validate() {
        // Quantité strictement positive (exigence 2.25)
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("La quantité doit être strictement positive.");
        }
        // Prix unitaire non négatif
        if (unitPriceHT == null || unitPriceHT.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("Le prix unitaire ne peut pas être négatif.");
        }
        // Les champs calculés doivent avoir été renseignés par le service avant la sauvegarde
        if (lineAmountHT == null || lineAmountTTC == null || vatAmount == null) {
            throw new IllegalStateException(
                "Les montants doivent être calculés avant la sauvegarde. " +
                "Appelez InvoiceCalculationService."
            );
        }
        // Initialisation des valeurs null à zéro
        if (discountAmount == null) discountAmount = BigDecimal.ZERO;
        if (specificTax == null) specificTax = BigDecimal.ZERO;
        if (vatRate == null) vatRate = BigDecimal.ZERO;
    }
}
