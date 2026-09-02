package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.CommentLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Repository
public interface CommentLineRepository extends JpaRepository<CommentLine, UUID>, JpaSpecificationExecutor<CommentLine> {

    /**
     * Trouve tous les commentaires d'une facture donnée.
     */
    List<CommentLine> findByInvoiceId(UUID invoiceId);

    /**
     * Suppression logique en masse par liste d'IDs.
     */
    @Modifying
    @Transactional
    @Query("UPDATE CommentLine c SET c.deleted = true WHERE c.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
