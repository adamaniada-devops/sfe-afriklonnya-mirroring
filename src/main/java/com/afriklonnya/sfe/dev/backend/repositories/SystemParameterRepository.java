package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.SystemParameter;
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

/**
 * Repository pour la gestion des paramètres système (séquences, dates de derniers rapports, etc.)
 */
@Repository
public interface SystemParameterRepository extends JpaRepository<SystemParameter, UUID>, JpaSpecificationExecutor<SystemParameter> {

    /**
     * Récupère un paramètre système pour un contribuable donné et une clé donnée.
     *
     * @param taxpayerId ID du contribuable
     * @param key        Clé du paramètre (ex: "Z_SEQUENCE", "LAST_Z_DATE")
     * @return Optional contenant le paramètre s'il existe
     */
    Optional<SystemParameter> findByTaxpayerIdAndKey(UUID taxpayerId, String key);

    /**
     * Récupère tous les paramètres d'un contribuable.
     *
     * @param taxpayerId ID du contribuable
     * @return Liste des paramètres
     */
    List<SystemParameter> findByTaxpayerId(UUID taxpayerId);

    /**
     * Vérifie l'existence d'un paramètre pour un contribuable et une clé.
     *
     * @param taxpayerId ID du contribuable
     * @param key        Clé du paramètre
     * @return true si le paramètre existe
     */
    boolean existsByTaxpayerIdAndKey(UUID taxpayerId, String key);

    /**
     * Suppression logique en masse par liste d'IDs.
     */
    @Modifying
    @Transactional
    @Query("UPDATE SystemParameter sp SET sp.deleted = true WHERE sp.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
