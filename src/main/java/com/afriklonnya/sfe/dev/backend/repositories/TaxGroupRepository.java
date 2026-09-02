package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.TaxGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TaxGroupRepository extends JpaRepository<TaxGroup, UUID>, JpaSpecificationExecutor<TaxGroup> {

    /**
     * Trouve un groupe de TVA par son label (ex: "A", "B", "C").
     */
    Optional<TaxGroup> findByLabel(String label);

    /**
     * Vérifie l'existence d'un label (pour garantir l'unicité).
     */
    boolean existsByLabel(String label);

    /**
     * Suppression logique en masse par liste d'IDs.
     */
    @Modifying
    @Transactional
    @Query("UPDATE TaxGroup tg SET tg.deleted = true WHERE tg.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
