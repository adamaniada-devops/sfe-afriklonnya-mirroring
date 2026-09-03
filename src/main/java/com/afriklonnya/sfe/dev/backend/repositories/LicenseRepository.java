package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.LicenseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LicenseRepository extends JpaRepository<LicenseEntity, UUID>, JpaSpecificationExecutor<LicenseEntity> {

    Optional<LicenseEntity> findByLicenseKey(String licenseKey);

    boolean existsByLicenseKey(String licenseKey);

    @Modifying
    @Transactional
    @Query("UPDATE LicenseEntity l SET l.revoked = true WHERE l.id IN :ids")
    void revokeAllById(@Param("ids") List<UUID> ids);

    // MODIF: remplacement de findValidLicensesByTaxpayerId par findValidLicensesByTaxpayerIfu
    @Query("""
           SELECT l FROM LicenseEntity l
           WHERE l.taxpayerIfu = :ifu
             AND l.revoked = false
             AND l.expiryDate >= :today
           """)
    List<LicenseEntity> findValidLicensesByTaxpayerIfu(
            @Param("ifu") String ifu,
            @Param("today") LocalDate today
    );
}
