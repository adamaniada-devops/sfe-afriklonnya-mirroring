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

        // =====================================================================
        // RECHERCHE DU DERNIER Z
        // =====================================================================

        /**
         * Dernier Z en date, quel qu'il soit (y compris celui du jour courant).
         *
         * <p>Utilisé en interne ou pour de la consultation, mais <b>pas</b> pour
         * calculer le début d'un X quotidien : il faut utiliser
         * {@link #findLastZReportBefore(UUID, LocalDateTime)} dans ce cas.</p>
         */
        @Query("""
                SELECT r FROM Report r
                WHERE r.taxpayer.id = :taxpayerId
                AND r.reportType = :reportType
                ORDER BY r.periodEnd DESC, r.generatedAt DESC
                """)
        Optional<Report> findLastReportByType(@Param("taxpayerId") UUID taxpayerId,
                                                @Param("reportType") ReportType reportType);

        /**
         * Dernier Z dont la période couverte se termine <b>strictement avant</b>
         * {@code before}.
         *
         * <p>C'est la méthode à utiliser pour calculer le début d'un X quotidien :
         * on veut le dernier Z qui a effectivement clôturé une journée
         * <i>antérieure</i> à la journée en cours, pour ne pas repartir d'un Z
         * partiel généré aujourd'hui.</p>
         *
         * @param taxpayerId identifiant du contribuable
         * @param before     borne haute exclusive (typiquement début du jour courant)
         */
        @Query("""
                SELECT r FROM Report r
                WHERE r.taxpayer.id = :taxpayerId
                AND r.reportType = com.afriklonnya.sfe.dev.backend.enums.ReportType.Z
                AND r.periodEnd < :before
                ORDER BY r.periodEnd DESC
                """)
        Optional<Report> findLastZReportBefore(@Param("taxpayerId") UUID taxpayerId,
                                                @Param("before") LocalDateTime before);

        /**
         * Raccourci rétro-compatible : dernier Z, toutes périodes confondues.
         *
         * @deprecated préférer {@link #findLastZReportBefore(UUID, LocalDateTime)}
         *             pour les calculs de période. Conservé pour compatibilité.
         */
        @Deprecated
        default Optional<Report> findLastZReport(UUID taxpayerId) {
                return findLastReportByType(taxpayerId, ReportType.Z);
        }

        // =====================================================================
        // RECHERCHE DU DERNIER A
        // =====================================================================

        /**
         * Dernier A en date, toutes périodes confondues.
         */
        @Query("""
                SELECT r FROM Report r
                WHERE r.taxpayer.id = :taxpayerId
                AND r.reportType = com.afriklonnya.sfe.dev.backend.enums.ReportType.A
                ORDER BY r.periodEnd DESC, r.generatedAt DESC
                """)
        Optional<Report> findLastAReport(@Param("taxpayerId") UUID taxpayerId);

        // =====================================================================
        // REQUÊTES PAR PÉRIODE
        // =====================================================================

        List<Report> findByTaxpayerIdAndReportTypeAndGeneratedAtBetweenOrderByGeneratedAtAsc(
                UUID taxpayerId, ReportType reportType, LocalDateTime start, LocalDateTime end);

        boolean existsByTaxpayerIdAndReportTypeAndGeneratedAtBetween(
                UUID taxpayerId, ReportType reportType, LocalDateTime start, LocalDateTime end);

        // =====================================================================
        // COMPTAGE ET FILTRAGE PAR TYPE (utile pour stats / pagination)
        // =====================================================================

        List<Report> findByTaxpayerIdAndReportTypeOrderByGeneratedAtDesc(
                UUID taxpayerId, ReportType reportType);

        long countByTaxpayerIdAndReportType(UUID taxpayerId, ReportType reportType);
}
