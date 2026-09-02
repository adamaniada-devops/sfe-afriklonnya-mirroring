package com.afriklonnya.sfe.dev.backend.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.entities.Customer;
import com.afriklonnya.sfe.dev.backend.enums.CustomerType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, UUID>, JpaSpecificationExecutor<Customer> {

    Optional<Customer> findByIfu(String ifu);
    Optional<Customer> findByRccm(String rccm);
    List<Customer> findByCustomerType(CustomerType customerType);
    List<Customer> findByTaxpayerId(UUID taxpayerId);
    boolean existsByIfu(String ifu);
    boolean existsByRccm(String rccm);

    @Modifying
    @Transactional
    @Query("UPDATE Customer c SET c.deleted = true WHERE c.id IN :ids")
    void softDeleteAllById(@Param("ids") List<UUID> ids);
}
