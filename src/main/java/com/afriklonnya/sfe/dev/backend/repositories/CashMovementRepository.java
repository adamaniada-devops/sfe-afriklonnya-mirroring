package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.CashMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CashMovementRepository extends JpaRepository<CashMovement, UUID> {

    List<CashMovement> findByTaxpayerIdOrderByOperationDateDesc(UUID taxpayerId);
}
