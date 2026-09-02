package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.Payment;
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
public interface PaymentRepository extends JpaRepository<Payment, UUID>, JpaSpecificationExecutor<Payment> {

    /**
     * Trouve tous les paiements d'une facture donnée.
     */
    List<Payment> findByInvoiceId(UUID invoiceId);

    /**
     * Suppression logique en masse par liste d'IDs.
     */
    @Modifying
    @Transactional
    @Query("UPDATE Payment p SET p.deleted = true WHERE p.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
