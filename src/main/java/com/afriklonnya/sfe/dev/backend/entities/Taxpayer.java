package com.afriklonnya.sfe.dev.backend.entities;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "sfe_taxpayers", indexes = {
    @Index(columnList = "ifu"),
    @Index(columnList = "rccm"),
    @Index(columnList = "trade_name")
})
@SQLDelete(sql = "UPDATE sfe_taxpayers SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Taxpayer extends IdentifiableEntity {

    @Column(name = "trade_name", length = 150, nullable = false)
    private String tradeName;

    @Column(length = 50, unique = true, nullable = false)
    private String ifu;

    @Column(length = 50, unique = true)
    private String rccm;

    @Column(columnDefinition = "TEXT")
    private String address;

    @Column(length = 20)
    private String phone;

    @Column(length = 100)
    private String email;

    @Column(name = "tax_office", length = 150)
    private String taxOffice;

    @Column(name = "tax_regime", length = 100)
    private String taxRegime;

    // NEW: URL du logo
    @Column(name = "logo_url", length = 500)
    private String logoUrl;

    @Builder.Default
    @OneToMany(mappedBy = "taxpayer", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<BankAccount> bankAccounts = new ArrayList<>();

    @OneToMany(mappedBy = "taxpayer", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<LicenseEntity> licenses = new ArrayList<>();

    @PrePersist
    @PreUpdate
    public void sanitizeInput() {
        this.tradeName = sanitize(this.tradeName, 150);
        this.ifu = sanitize(this.ifu, 50);
        this.rccm = sanitize(this.rccm, 50);
        this.address = sanitize(this.address, 1000);
        this.phone = sanitize(this.phone, 20);
        this.email = sanitize(this.email, 100);
        this.taxOffice = sanitize(this.taxOffice, 150);
        this.taxRegime = sanitize(this.taxRegime, 100);
        this.logoUrl = sanitize(this.logoUrl, 500);   // ← nettoyage du logoUrl
    }

    private String sanitize(String input, int maxLength) {
        if (input == null) return null;
        String clean = Jsoup.clean(input.trim(), Safelist.none());
        return clean.length() > maxLength ? clean.substring(0, maxLength) : clean;
    }
}
