package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.Item;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ItemRepository extends JpaRepository<Item, UUID>, JpaSpecificationExecutor<Item> {

    /**
     * Trouve un article par son code unique (itemCode).
     */
    Optional<Item> findByItemCode(String itemCode);

    /**
     * Vérifie l'existence d'un code article.
     */
    boolean existsByItemCode(String itemCode);

    // ====================== MÉTHODES MULTI-TENANT ======================

    /**
     * Vérifie l'existence d'un article par code, scopé sur le contribuable.
     * Indispensable pour l'initialisation (idempotence par tenant).
     */
    boolean existsByTaxpayerIdAndItemCode(UUID taxpayerId, String itemCode);

    /**
     * Récupère un article par code, scopé sur le contribuable.
     */
    Optional<Item> findByTaxpayerIdAndItemCode(UUID taxpayerId, String itemCode);

    /**
     * Liste tous les articles d'un contribuable.
     */
    List<Item> findByTaxpayerId(UUID taxpayerId);

    // ====================== SUPPRESSION LOGIQUE EN MASSE ======================

    /**
     * Suppression logique en masse.
     * Utilisation du champ 'deleted' (hérité de AbstractAuditingEntity).
     */
    @Modifying
    @Transactional
    @Query("UPDATE Item i SET i.deleted = true WHERE i.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);

    // ====================== MÉTHODES POUR LES STATISTIQUES ======================

    /**
     * Somme des quantités en stock de tous les articles non supprimés.
     * Retourne 0 si aucun article.
     */
    @Query("SELECT COALESCE(SUM(i.stockQuantity), 0) FROM Item i WHERE i.deleted = false")
    BigDecimal sumStockQuantity();
}
