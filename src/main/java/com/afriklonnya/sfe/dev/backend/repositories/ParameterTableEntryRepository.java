package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.ParameterTableEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ParameterTableEntryRepository extends JpaRepository<ParameterTableEntry, UUID> {

    List<ParameterTableEntry> findByTableCodeOrderByEntryCodeAsc(String tableCode);

    Optional<ParameterTableEntry> findByTableCodeAndEntryCode(String tableCode, String entryCode);
}
