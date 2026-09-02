package com.afriklonnya.sfe.dev.backend.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.entities.Permission;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PermissionRepository extends JpaRepository<Permission, UUID>, JpaSpecificationExecutor<Permission> {

    /**
     * Trouve une permission par son nom unique.
     * @param name Le nom de la permission (ex: "READ_USER")
     * @return Un Optional contenant la permission si elle existe
     */
    Optional<Permission> findByName(String name);

    /**
     * Vérifie si une permission existe déjà avec ce nom.
     * Utile pour la validation lors de la création.
     */
    boolean existsByName(String name);

    @Modifying
    @Transactional
    @Query("UPDATE Permission p SET p.deleted = true WHERE p.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
