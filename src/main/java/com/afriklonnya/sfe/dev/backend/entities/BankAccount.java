package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.fasterxml.jackson.annotation.JsonIgnore;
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
 * <p><b>Note Jackson :</b> la back-reference {@code taxpayer} est annotée {@link JsonIgnore}
 * afin d'éviter une récursion infinie lors de la sérialisation JSON
 * (par exemple dans {@code ElectronicJournalV1Service} qui produit un snapshot
 * du graphe d'objets pour le journal électronique inaltérable).</p>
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
     *
     * <p>⚠️ {@link JsonIgnore} : ne jamais sérialiser cette back-reference, sinon
     * Jackson boucle indéfiniment (Taxpayer → bankAccounts → BankAccount → taxpayer → ...).</p>
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", nullable = false)
    @JsonIgnore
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
