package com.afriklonnya.sfe.dev.backend.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import com.afriklonnya.sfe.dev.backend.entities.McfConfig;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface McfConfigRepository extends JpaRepository<McfConfig, UUID>, JpaSpecificationExecutor<McfConfig> {

    // Récupérer l'unique configuration d'un contribuable
    Optional<McfConfig> findByTaxpayerId(UUID taxpayerId);

    @Modifying
    @Transactional
    @Query("UPDATE McfConfig m SET m.deleted = true WHERE m.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
