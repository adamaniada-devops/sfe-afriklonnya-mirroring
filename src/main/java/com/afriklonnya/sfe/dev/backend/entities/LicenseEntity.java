package com.afriklonnya.sfe.dev.backend.entities;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import java.time.LocalDate;

@Entity
@Table(name = "sfe_licenses", indexes = {
    @Index(columnList = "licenseKey"),
    @Index(columnList = "taxpayer_id")
})
@SQLDelete(sql = "UPDATE sfe_licenses SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class LicenseEntity extends IdentifiableEntity {

    @Column(nullable = false, unique = true, length = 36)
    private String licenseKey;

    @Column(nullable = false, length = 500)
    private String signature;

    @Column(nullable = false)
    private LocalDate expiryDate;

    @Builder.Default
    @Column(nullable = false)
    private int maxUsers = 1;

    @Builder.Default
    @Column(nullable = false)
    private boolean revoked = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", referencedColumnName = "id", nullable = false)
    private Taxpayer taxpayer;
}
