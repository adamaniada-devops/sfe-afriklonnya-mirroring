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

    /**
     * Récupère les licences valides (non révoquées et non expirées) pour un contribuable donné.
     */
    @Query("""
           SELECT l FROM LicenseEntity l
           WHERE l.taxpayer.id = :taxpayerId
             AND l.revoked = false
             AND l.expiryDate >= :today
           """)
    List<LicenseEntity> findValidLicensesByTaxpayerId(
            @Param("taxpayerId") UUID taxpayerId,
            @Param("today") LocalDate today
    );
}
