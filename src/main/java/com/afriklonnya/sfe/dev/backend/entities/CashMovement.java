package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.enums.CashOperationType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Dépôt ou retrait de numéraire (spec SFE §2.13). Journalisé dans le journal électronique.
 */
@Entity
@Table(name = "sfe_cash_movements", indexes = {
        @Index(columnList = "taxpayer_id")
})
@Getter
@Setter
@NoArgsConstructor
public class CashMovement extends IdentifiableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", nullable = false)
    private Taxpayer taxpayer;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation_type", nullable = false, length = 20)
    private CashOperationType operationType;

    @Column(precision = 19, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "operation_date", nullable = false)
    private Instant operationDate;

    @Column(length = 255)
    private String reason;

    @Column(length = 50)
    private String reference;
}
