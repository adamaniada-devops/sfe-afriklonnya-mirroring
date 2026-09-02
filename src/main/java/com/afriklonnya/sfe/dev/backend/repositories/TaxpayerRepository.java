package com.afriklonnya.sfe.dev.backend.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TaxpayerRepository extends JpaRepository<Taxpayer, UUID>, JpaSpecificationExecutor<Taxpayer> {

    /**
     * Trouve un contribuable par son IFU (unique).
     */
    Optional<Taxpayer> findByIfu(String ifu);

    /**
     * Trouve un contribuable par son RCCM (unique).
     */
    Optional<Taxpayer> findByRccm(String rccm);

    /**
     * Vérifie si un IFU existe déjà.
     */
    boolean existsByIfu(String ifu);

    /**
     * Vérifie si un RCCM existe déjà.
     */
    boolean existsByRccm(String rccm);

    /**
     * Suppression logique en masse par liste d'IDs.
     */
    @Modifying
    @Transactional
    @Query("UPDATE Taxpayer t SET t.deleted = true WHERE t.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
