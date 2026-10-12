/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-08-31 12:23:33
 * @LastEditTime: 2026-10-11 14:17:44
 * @LastEditors: NIADA Adama
 * @Description: 
 */
package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.enums.PaymentMode;
import com.fasterxml.jackson.annotation.JsonBackReference;   // ⭐ AJOUT
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;

import java.math.BigDecimal;

@Entity
@Table(name = "sfe_payments")
@SQLDelete(sql = "UPDATE sfe_payments SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@SuperBuilder
public class Payment extends IdentifiableEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 20)
    private PaymentMode paymentMode;

    @Column(precision = 19, scale = 4, nullable = false)
    private BigDecimal amount;

    @Column(length = 100)
    private String reference;  // ex: numéro chèque, ID transaction mobile money

    @Column(length = 100)
    private String bank;       // Organisme émetteur (banque, opérateur mobile)

    // ⭐ AJOUT : @JsonBackReference("invoice-payments")
    //    — apparié avec @JsonManagedReference("invoice-payments") sur Invoice.payments
    @JsonBackReference("invoice-payments")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @PrePersist
    public void validate() {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("Le montant du paiement doit être strictement positif.");
        }
    }
}
