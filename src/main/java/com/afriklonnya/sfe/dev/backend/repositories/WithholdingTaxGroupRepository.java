package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.WithholdingTaxGroup;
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
public interface WithholdingTaxGroupRepository extends JpaRepository<WithholdingTaxGroup, UUID>, JpaSpecificationExecutor<WithholdingTaxGroup> {

    /**
     * Trouve un groupe de prélèvement par son label (ex: "A", "B", "C").
     */
    Optional<WithholdingTaxGroup> findByLabel(String label);

    /**
     * Vérifie l'existence d'un label (pour garantir l'unicité).
     */
    boolean existsByLabel(String label);

    /**
     * Suppression logique en masse par liste d'IDs.
     */
    @Modifying
    @Transactional
    @Query("UPDATE WithholdingTaxGroup wtg SET wtg.deleted = true WHERE wtg.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
