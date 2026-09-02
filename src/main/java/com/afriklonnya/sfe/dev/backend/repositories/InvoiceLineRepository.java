package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.InvoiceLine;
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
public interface InvoiceLineRepository extends JpaRepository<InvoiceLine, UUID>, JpaSpecificationExecutor<InvoiceLine> {

    /**
     * Trouve toutes les lignes d'une facture donnée, triées par numéro de ligne.
     */
    List<InvoiceLine> findByInvoiceIdOrderByLineNumber(UUID invoiceId);

    /**
     * Suppression logique en masse.
     */
    @Modifying
    @Transactional
    @Query("UPDATE InvoiceLine il SET il.deleted = true WHERE il.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
