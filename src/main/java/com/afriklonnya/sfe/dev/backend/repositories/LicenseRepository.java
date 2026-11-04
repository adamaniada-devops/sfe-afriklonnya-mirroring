package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.LicenseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LicenseRepository extends JpaRepository<LicenseEntity, UUID>, JpaSpecificationExecutor<LicenseEntity> {

    Optional<LicenseEntity> findByLicenseKey(String licenseKey);

    boolean existsByLicenseKey(String licenseKey);

    @Query("""
           SELECT l FROM LicenseEntity l
           WHERE l.taxpayerIfu = :ifu
             AND l.expiryDate >= :today
           """)
    List<LicenseEntity> findValidLicensesByTaxpayerIfu(
            @Param("ifu") String ifu,
            @Param("today") LocalDate today
    );

    /** Licences dont l'échéance tombe dans la fenêtre [from, to] (alertes d'expiration). */
    @Query("""
           SELECT l FROM LicenseEntity l
           WHERE l.expiryDate BETWEEN :from AND :to
           """)
    List<LicenseEntity> findExpiringBetween(
            @Param("from") LocalDate from,
            @Param("to") LocalDate to
    );
}
