/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-08-31 12:23:33
 * @LastEditTime: 2026-10-11 14:23:44
 * @LastEditors: NIADA Adama
 * @Description: 
 */
package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.fasterxml.jackson.annotation.JsonBackReference;            // ⭐ AJOUT
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/**
 * Compte bancaire rattaché à un contribuable.
 *
 * <p><b>Note Jackson :</b> la back-reference {@code taxpayer} est annotée
 * {@link JsonBackReference} pour casser la récursion infinie
 * (Taxpayer → bankAccounts → BankAccount → taxpayer → ...).
 * Elle est appariée avec le {@code @JsonManagedReference("taxpayer-bank-accounts")}
 * déclaré sur {@link Taxpayer#getBankAccounts()}.</p>
 */
@Entity
@Table(name = "sfe_taxpayer_bank_accounts", indexes = {
    @Index(columnList = "taxpayer_id"),
    @Index(columnList = "accountNumber")
})
@SQLDelete(sql = "UPDATE sfe_taxpayer_bank_accounts SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class BankAccount extends IdentifiableEntity {

    /**
     * Contribuable propriétaire du compte bancaire.
     */
    @JsonBackReference("taxpayer-bank-accounts")   // ⭐ remplace @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", nullable = false)
    private Taxpayer taxpayer;

    @Column(length = 50, unique = true)
    private String accountNumber;

    @Column(length = 100)
    private String bankName;

    @Column(length = 10)
    private String currency; // "XOF", "EUR", ...

    @PrePersist
    @PreUpdate
    public void sanitize() {
        if (accountNumber != null) {
            accountNumber = Jsoup.clean(accountNumber.trim(), Safelist.none()).toUpperCase();
        }
        if (bankName != null) {
            bankName = Jsoup.clean(bankName.trim(), Safelist.none());
        }
        if (currency != null) {
            currency = Jsoup.clean(currency.trim().toUpperCase(), Safelist.none());
        }
    }
}
