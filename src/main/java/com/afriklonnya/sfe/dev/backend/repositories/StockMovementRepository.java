package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface StockMovementRepository extends JpaRepository<StockMovement, UUID>, JpaSpecificationExecutor<StockMovement> {

    // Ajout pour récupérer le dernier mouvement d'un article
    Optional<StockMovement> findFirstByItemIdOrderByCreatedAtDesc(UUID itemId);

    // Mouvements d'un contribuable, pour le rapport d'inventaire (spec §2.20)
    List<StockMovement> findByItemTaxpayerIdOrderByCreatedAtAsc(UUID taxpayerId);

    @Modifying
    @Transactional
    @Query("UPDATE StockMovement p SET p.deleted = true WHERE p.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
