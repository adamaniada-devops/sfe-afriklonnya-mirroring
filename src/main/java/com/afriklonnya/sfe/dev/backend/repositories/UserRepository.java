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
     * Utile pour les contraintes d'unicité combinées.
     */
    boolean existsByUsernameOrEmailOrPhone(String username, String email, String phone);

    /**
     * NOUVELLE MÉTHODE : Recherche un utilisateur par n'importe quel identifiant
     * (username OU email OU phone)
     * 
     * Très utile pour le login, forgot password, etc.
     */
    @Query("""
            SELECT u FROM User u 
            WHERE (u.username = :identifier AND u.username IS NOT NULL)
                OR (u.email = :identifier AND u.email IS NOT NULL)
                OR (u.phone = :identifier AND u.phone IS NOT NULL)
            """)
    Optional<User> findByIdentifier(@Param("identifier") String identifier);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.deleted = true WHERE u.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
