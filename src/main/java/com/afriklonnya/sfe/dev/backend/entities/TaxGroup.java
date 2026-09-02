package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

import java.math.BigDecimal;

@Entity
@Table(name = "sfe_tax_groups", indexes = {
    @Index(columnList = "label"),
})
@SQLDelete(sql = "UPDATE sfe_tax_groups SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class TaxGroup extends IdentifiableEntity {

    @Column(length = 100, nullable = false)
    private String name; // Nom (ex: Groupe A, Groupe B, etc.)

    @Column(length = 10, nullable = false)
    private String label; // Étiquette (ex: A, B, C, D ou E selon les normes DGI)

    @Column(name = "vat_rate", precision = 5, scale = 2, nullable = false)
    private BigDecimal vatRate; // Taux TVA applicable (ex: 18.00)

    @Column(length = 255)
    private String description;

    @PrePersist
    @PreUpdate
    public void validateAndSanitize() {

        if (vatRate == null || vatRate.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("The VAT rate must be a positive value.");
        }

        // Sanitization
        this.name = sanitize(this.name, 100);
        this.label = sanitize(this.label.toUpperCase(), 10);
        this.description = sanitize(this.description, 255);
    }

    private String sanitize(String input, int maxLength) {
        if (input == null) return null;
        String clean = Jsoup.clean(input.trim(), Safelist.none());
        if (clean.isEmpty()) return null;
        return clean.length() > maxLength ? clean.substring(0, maxLength) : clean;
    }
}
