package com.afriklonnya.sfe.dev.backend.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProfileRepository extends JpaRepository<Profile, UUID>, JpaSpecificationExecutor<Profile> {

    List<Profile> findByTaxpayerId(UUID taxpayerId);

    boolean existsByNameAndTaxpayerId(String name, UUID taxpayerId);

    // Nouvelle méthode pour vérifier l'existence d'un profil global (sans contribuable)
    boolean existsByNameAndTaxpayerIsNull(String name);

    // Nouvelle méthode pour récupérer un profil global par son nom
    Optional<Profile> findByNameAndTaxpayerIsNull(String name);

    Optional<Profile> findByName(String name);

    // À la place de existsByNameAndTaxpayerIsNull
    boolean existsByNameAndTaxpayer(String name, Taxpayer taxpayer);

    // À la place de findByNameAndTaxpayerIsNull
    Optional<Profile> findByNameAndTaxpayer(String name, Taxpayer taxpayer);

    @Modifying
    @Transactional
    @Query("UPDATE Profile p SET p.deleted = true WHERE p.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
