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
    @Index(columnList = "license_key"),
    @Index(columnList = "taxpayer_ifu")
})
@SQLDelete(sql = "UPDATE sfe_licenses SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class LicenseEntity extends IdentifiableEntity {

    // @Column(name = "license_key", nullable = false, unique = true, length = 2000)
    // private String licenseKey;

    @Column(name = "license_key", nullable = false, unique = true, columnDefinition = "TEXT")
    private String licenseKey;

    @Column(name = "signature", nullable = false, length = 500)
    private String signature;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Builder.Default
    @Column(name = "max_users", nullable = false)
    private int maxUsers = 1;

    @Builder.Default
    @Column(name = "revoked", nullable = false)
    private boolean revoked = false;

    @Column(name = "taxpayer_ifu", nullable = false, length = 50)
    private String taxpayerIfu;

    @Column(name = "taxpayer_name", nullable = false, length = 150)
    private String taxpayerName;
}
