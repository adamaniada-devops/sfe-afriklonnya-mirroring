package com.afriklonnya.sfe.dev.backend.entities;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "sfe_profiles", indexes = {
    @Index(columnList = "name"),
    @Index(columnList = "taxpayer_id")
})
@SQLDelete(sql = "UPDATE sfe_profiles SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Profile extends IdentifiableEntity {

    @Column(length = 100, nullable = false)
    private String name;

    @Column(length = 255)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", referencedColumnName = "id", nullable = true)  // ← true
    private Taxpayer taxpayer;

    @ManyToMany
    @JoinTable(
        name = "sfe_profiles_permissions",
        joinColumns = @JoinColumn(name = "profile_id"),
        inverseJoinColumns = @JoinColumn(name = "permission_id")
    )
    @Builder.Default
    private Set<Permission> permissions = new HashSet<>();

    @PrePersist
    @PreUpdate
    public void sanitizeInput() {
        if (name != null) {
            String clean = Jsoup.clean(name.trim(), Safelist.none());
            clean = clean.replaceAll("\\s+", " ");
            this.name = clean.length() > 100 ? clean.substring(0, 100) : clean;
        }
        if (description != null) {
            String clean = Jsoup.clean(description.trim(), Safelist.none());
            this.description = clean.length() > 255 ? clean.substring(0, 255) : clean;
        }
    }
}
