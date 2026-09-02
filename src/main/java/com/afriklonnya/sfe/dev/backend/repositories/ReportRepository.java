package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.Report;
import com.afriklonnya.sfe.dev.backend.enums.ReportType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReportRepository extends JpaRepository<Report, UUID>, JpaSpecificationExecutor<Report> {

    @Query("SELECT r FROM Report r WHERE r.taxpayer.id = :taxpayerId AND r.reportType = 'Z' ORDER BY r.generatedAt DESC")
    Optional<Report> findLastZReport(@Param("taxpayerId") UUID taxpayerId);

    @Query("SELECT r FROM Report r WHERE r.taxpayer.id = :taxpayerId AND r.reportType = 'A' ORDER BY r.generatedAt DESC")
    Optional<Report> findLastAReport(@Param("taxpayerId") UUID taxpayerId);

    List<Report> findByTaxpayerIdAndReportTypeAndGeneratedAtBetweenOrderByGeneratedAtAsc(
            UUID taxpayerId, ReportType reportType, LocalDateTime start, LocalDateTime end);

    boolean existsByTaxpayerIdAndReportTypeAndGeneratedAtBetween(
            UUID taxpayerId, ReportType reportType, LocalDateTime start, LocalDateTime end);
}
