package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.enums.StockMovementType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;

@Entity
@Table(name = "sfe_stock_movements", indexes = {
    @Index(columnList = "item_id"),
    @Index(columnList = "reference")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class StockMovement extends IdentifiableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id", nullable = false)
    private Item item;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 20)
    private StockMovementType movementType;

    // Quantité signée : positive = entrée, négative = sortie
    @Column(precision = 19, scale = 4, nullable = false)
    private BigDecimal quantity;

    // Quantité en stock APRÈS ce mouvement (pour éviter de recalculer)
    @Column(name = "stock_after", precision = 19, scale = 4, nullable = false)
    private BigDecimal stockAfter;

    // Référence externe (ex: numéro de facture, bon de commande)
    @Column(length = 50)
    private String reference;

    @Column(length = 255)
    private String note;

    @PrePersist
    public void prePersist() {
        if (this.quantity == null) {
            throw new IllegalStateException("La quantité est obligatoire.");
        }
        if (this.movementType == null) {
            throw new IllegalStateException("Le type de mouvement est obligatoire.");
        }
    }
}
