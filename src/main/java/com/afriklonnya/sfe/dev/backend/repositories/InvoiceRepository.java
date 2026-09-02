package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.Invoice;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, UUID>, JpaSpecificationExecutor<Invoice> {

        // ====================== MÉTHODES EXISTANTES ======================

        /**
         * Trouve une facture par son numéro et son année.
         */
        Optional<Invoice> findByInvoiceNumberAndYear(String invoiceNumber, Integer year);

        /**
         * Vérifie l'existence d'un numéro de facture pour une année donnée.
         */
        boolean existsByInvoiceNumberAndYear(String invoiceNumber, Integer year);

        /**
         * Trouve toutes les factures d'un contribuable.
         */
        List<Invoice> findByTaxpayerId(UUID taxpayerId);

        /**
         * Trouve toutes les factures d'un point de vente.
         */
        List<Invoice> findByPointOfSaleId(UUID pointOfSaleId);

        Optional<Invoice> findTopByInvoiceTypeAndYearOrderByInvoiceNumberDesc(InvoiceType type, Integer year);

        @Query(value = "SELECT pg_advisory_xact_lock(hashtext(:lockKey))", nativeQuery = true)
        Long lockInvoiceNumber(@Param("lockKey") String lockKey);

        /**
         * Suppression logique en masse.
         * Utilisation du champ 'deleted' (hérité de AbstractAuditingEntity).
         */
        @Modifying
        @Transactional
        @Query("UPDATE Invoice i SET i.deleted = true WHERE i.id IN :ids")
        void softDeleteAllById(@Param("ids") List<UUID> ids);

        // ====================== MÉTHODES POUR LES STATISTIQUES ======================

        /**
         * Somme des montants TTC de toutes les factures non supprimées.
         */
        @Query("SELECT COALESCE(SUM(i.totalTTC), 0) FROM Invoice i WHERE i.deleted = false")
        BigDecimal sumTotalTTC();

        /**
         * Somme des montants TVA de toutes les factures non supprimées.
         */
        @Query("SELECT COALESCE(SUM(i.totalVAT), 0) FROM Invoice i WHERE i.deleted = false")
        BigDecimal sumTotalVAT();

        /**
         * Compte le nombre de factures groupées par statut.
         */
        @Query("SELECT i.status, COUNT(i) FROM Invoice i WHERE i.deleted = false GROUP BY i.status")
        List<Object[]> countGroupByStatus();

        // ====================== MÉTHODES POUR LES RAPPORTS X, Z, A ======================

        /**
         * Récupère toutes les factures d'un contribuable sur une période donnée,
         * excluant celles supprimées logiquement.
         * Utilisée pour les rapports X, Z et A.
         *
         * @param taxpayerId ID du contribuable
         * @param start      Date de début (inclus)
         * @param end        Date de fin (inclus)
         * @return Liste des factures de la période
         */
        @Query("SELECT i FROM Invoice i WHERE i.taxpayer.id = :taxpayerId AND i.issueDateTime BETWEEN :start AND :end AND i.deleted = false")
        List<Invoice> findByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(
                @Param("taxpayerId") UUID taxpayerId,
                @Param("start") LocalDateTime start,
                @Param("end") LocalDateTime end);

        /**
         * Compte le nombre de factures d'un contribuable sur une période donnée,
         * excluant celles supprimées logiquement.
         * Utile pour vérifier l'existence de données avant de générer un rapport.
         *
         * @param taxpayerId ID du contribuable
         * @param start      Date de début (inclus)
         * @param end        Date de fin (inclus)
         * @return Nombre de factures
         */
        @Query("SELECT COUNT(i) FROM Invoice i WHERE i.taxpayer.id = :taxpayerId AND i.issueDateTime BETWEEN :start AND :end AND i.deleted = false")
        long countByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(
                @Param("taxpayerId") UUID taxpayerId,
                @Param("start") LocalDateTime start,
                @Param("end") LocalDateTime end);

        /**
         * Récupère les factures d'un contribuable sur une période donnée, triées par date,
         * excluant celles supprimées logiquement.
         * Utilisée pour l'export ou l'affichage chronologique.
         *
         * @param taxpayerId ID du contribuable
         * @param start      Date de début (inclus)
         * @param end        Date de fin (inclus)
         * @return Liste des factures triées par date d'émission croissante
         */
        @Query("SELECT i FROM Invoice i WHERE i.taxpayer.id = :taxpayerId AND i.issueDateTime BETWEEN :start AND :end AND i.deleted = false ORDER BY i.issueDateTime ASC")
        List<Invoice> findByTaxpayerIdAndIssueDateTimeBetweenOrderByIssueDateTimeAsc(
                @Param("taxpayerId") UUID taxpayerId,
                @Param("start") LocalDateTime start,
                @Param("end") LocalDateTime end);

        /**
         * Récupère les factures d'un type donné pour un contribuable sur une période,
         * excluant celles supprimées logiquement.
         * Utile pour les rapports détaillés par type de facture.
         *
         * @param taxpayerId   ID du contribuable
         * @param invoiceType  Type de facture (FV, FA, etc.)
         * @param start        Date de début (inclus)
         * @param end          Date de fin (inclus)
         * @return Liste des factures du type spécifié
         */
        @Query("SELECT i FROM Invoice i WHERE i.taxpayer.id = :taxpayerId AND i.invoiceType = :invoiceType AND i.issueDateTime BETWEEN :start AND :end AND i.deleted = false")
        List<Invoice> findByTaxpayerIdAndInvoiceTypeAndIssueDateTimeBetweenAndDeletedFalse(
                @Param("taxpayerId") UUID taxpayerId,
                @Param("invoiceType") InvoiceType invoiceType,
                @Param("start") LocalDateTime start,
                @Param("end") LocalDateTime end);
}
