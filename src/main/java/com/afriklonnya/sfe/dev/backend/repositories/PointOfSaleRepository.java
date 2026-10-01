package com.afriklonnya.sfe.dev.backend.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.entities.PointOfSale;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PointOfSaleRepository
        extends JpaRepository<PointOfSale, UUID>, JpaSpecificationExecutor<PointOfSale> {

    // ─────────── Recherches par taxpayer ───────────

    List<PointOfSale> findByTaxpayerId(UUID taxpayerId);

    List<PointOfSale> findByTaxpayerIdAndDeletedFalse(UUID taxpayerId);

    List<PointOfSale> findByTaxpayerIdAndActiveTrueAndDeletedFalse(UUID taxpayerId);

    Optional<PointOfSale> findByPosCodeAndTaxpayerId(String posCode, UUID taxpayerId);

    boolean existsByPosCodeAndTaxpayerId(String posCode, UUID taxpayerId);

    boolean existsByTaxpayerIdAndPosCode(UUID taxpayerId, String posCode);

    @Query("""
           SELECT CASE WHEN COUNT(p) > 0 THEN true ELSE false END
           FROM PointOfSale p
           WHERE p.taxpayer.id = :taxpayerId
             AND p.posCode = :posCode
             AND p.deleted = false
           """)
    boolean existsActiveByTaxpayerIdAndPosCode(
            @Param("taxpayerId") UUID taxpayerId,
            @Param("posCode") String posCode);

    @Query("""
           SELECT p FROM PointOfSale p
           WHERE p.taxpayer.id = :taxpayerId
             AND p.posCode = :posCode
           """)
    Optional<PointOfSale> findAnyByTaxpayerIdAndPosCode(
            @Param("taxpayerId") UUID taxpayerId,
            @Param("posCode") String posCode);

    // ─────────── Comptage factures rattachées (validation suppression) ───────────

    /**
     * Compte les factures non supprimées rattachées à un PDV.
     * Utilisé pour empêcher la suppression d'un PDV déjà utilisé.
     */
    @Query("""
           SELECT COUNT(i) FROM Invoice i
           WHERE i.pointOfSale.id = :posId
             AND i.deleted = false
           """)
    long countActiveInvoicesByPointOfSaleId(@Param("posId") UUID posId);

    // ─────────── Suppression logique en masse ───────────

    @Modifying
    @Transactional
    @Query("UPDATE PointOfSale p SET p.deleted = true WHERE p.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
