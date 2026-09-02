package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.enums.CustomerType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

@Entity
@Table(name = "sfe_customers", indexes = {
    @Index(columnList = "taxpayer_id"),
    @Index(columnList = "ifu"),
    @Index(columnList = "name"),
    @Index(columnList = "rccm")
})
@SQLDelete(sql = "UPDATE sfe_customers SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Customer extends IdentifiableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", referencedColumnName = "id", nullable = false)
    private Taxpayer taxpayer;

    @Enumerated(EnumType.STRING)
    @Column(name = "customer_type", length = 5, nullable = false)
    private CustomerType customerType;

    @Column(length = 50)
    private String ifu;

    @Column(length = 50, unique = true)
    private String rccm;

    @Column(length = 150, nullable = false)
    private String name;

    @Column(name = "company_name", length = 150)
    private String companyName;

    @Column(columnDefinition = "TEXT")
    private String address;

    @Column(length = 20)
    private String phone;

    @Column(length = 100)
    private String email;

    @PrePersist
    @PreUpdate
    public void validateAndSanitize() {
        // 1. Validation de l'IFU selon les règles SFE
        if (customerType != null && customerType.isIfuRequired() && (ifu == null || ifu.trim().isEmpty())) {
            throw new IllegalStateException("IFU is mandatory for: " + customerType.getDescription());
        }

        // 2. Validation de la présence du contribuable
        if (taxpayer == null) {
            throw new IllegalStateException("A customer must be associated with a taxpayer.");
        }

        // 3. Sanitization
        this.name = sanitize(this.name, 150);
        this.ifu = sanitize(this.ifu, 50);
        this.rccm = sanitize(this.rccm, 50);
        this.companyName = sanitize(this.companyName, 150);
        this.address = sanitize(this.address, 1000);
        this.phone = sanitize(this.phone, 20);
        this.email = sanitize(this.email, 100);
    }

    private String sanitize(String input, int maxLength) {
        if (input == null) return null;
        String clean = Jsoup.clean(input.trim(), Safelist.none());
        if (clean.isEmpty()) return null;
        return clean.length() > maxLength ? clean.substring(0, maxLength) : clean;
    }
}
