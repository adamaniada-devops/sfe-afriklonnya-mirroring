package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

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
public class BankAccount extends IdentifiableEntity {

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
