package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.Counter;
import com.afriklonnya.sfe.dev.backend.enums.CounterType;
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

@Repository
public interface CounterRepository extends JpaRepository<Counter, UUID>, JpaSpecificationExecutor<Counter> {

    Optional<Counter> findByTaxpayerIdAndCounterType(UUID taxpayerId, CounterType counterType);

    List<Counter> findByTaxpayerId(UUID taxpayerId);

    boolean existsByTaxpayerIdAndCounterType(UUID taxpayerId, CounterType counterType);

    @Modifying
    @Transactional
    @Query("UPDATE Counter c SET c.deleted = true WHERE c.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
