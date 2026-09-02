package com.afriklonnya.sfe.dev.backend.entities;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;

@Entity
@Table(name = "sfe_permissions", indexes = @Index(columnList = "name"))
@SQLDelete(sql = "UPDATE sfe_permissions SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Permission extends IdentifiableEntity {

    @Column(length = 100, unique = true, nullable = false)
    private String name;

    @Column(length = 255)
    private String description;

    @PrePersist
    @PreUpdate
    public void sanitizeInput() {
        // Nettoyage du nom
        if (name != null) {
            String clean = Jsoup.clean(name.trim(), Safelist.none());
            clean = clean.replaceAll("\\s+", " ");
            clean = clean.toUpperCase();
            name = clean.length() > 100 ? clean.substring(0, 100) : clean;
        }

        // Nettoyage de la description
        if (description != null) {
            String clean = Jsoup.clean(description.trim(), Safelist.none());
            description = clean.length() > 255 ? clean.substring(0, 255) : clean;
        }
    }
}
