package com.afriklonnya.sfe.dev.backend.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.entities.User;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    Optional<User> findByUsername(String username);
    Optional<User> findByEmail(String email);
    Optional<User> findByPhone(String phone);

    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
    boolean existsByPhone(String phone);

    /**
     * Vérifie si un utilisateur existe avec au moins un de ces identifiants.
     */
    boolean existsByUsernameOrEmailOrPhone(String username, String email, String phone);

    /**
     * Recherche un utilisateur par n'importe quel identifiant (username OU email OU phone)
     */
    @Query("""
            SELECT u FROM User u
            WHERE (u.username = :identifier AND u.username IS NOT NULL)
                OR (u.email = :identifier AND u.email IS NOT NULL)
                OR (u.phone = :identifier AND u.phone IS NOT NULL)
            """)
    Optional<User> findByIdentifier(@Param("identifier") String identifier);

    /**
     * Récupère directement l'ID du Taxpayer rattaché à un utilisateur,
     * sans passer par les proxies LAZY de Profile / Taxpayer.
     *
     * LEFT JOIN volontaire : renvoie un Optional vide si l'utilisateur n'a
     * pas de profil, ou si son profil est "global" (sans taxpayer).
     *
     * ➜ Corrige définitivement la LazyInitializationException de
     *   UserUtils.getCurrentUserTaxpayerId() appelée hors transaction.
     */
    @Query("""
            SELECT t.id
            FROM User u
            LEFT JOIN u.profile p
            LEFT JOIN p.taxpayer t
            WHERE u.id = :userId
            """)
    Optional<UUID> findTaxpayerIdByUserId(@Param("userId") UUID userId);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.deleted = true WHERE u.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);

    /**
     * Utilisateurs actifs d'un contribuable disposant d'une permission donnée
     * (destinataires des étapes checker / certifier).
     */
    @Query("""
            SELECT DISTINCT u FROM User u
            JOIN u.profile p
            JOIN p.taxpayer t
            JOIN p.permissions perm
            WHERE t.id = :taxpayerId
              AND perm.name = :permissionName
              AND u.active = true
            """)
    List<User> findActiveUsersByTaxpayerAndPermission(@Param("taxpayerId") UUID taxpayerId,
                                                      @Param("permissionName") String permissionName);

    /** Tous les utilisateurs actifs d'un contribuable (ex. alerte de licence). */
    @Query("""
            SELECT u FROM User u
            JOIN u.profile p
            JOIN p.taxpayer t
            WHERE t.id = :taxpayerId
              AND u.active = true
            """)
    List<User> findActiveUsersByTaxpayer(@Param("taxpayerId") UUID taxpayerId);
}
