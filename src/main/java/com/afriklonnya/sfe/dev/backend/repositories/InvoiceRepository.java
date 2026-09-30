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

        /**
         * @deprecated Conservé pour compatibilité. Préférer
         *             {@link #findLastInvoiceNumberByPrefixAndYear(String, Integer)}
         *             qui n'est pas affecté par {@code @Where(is_deleted = false)}.
         */
        @Deprecated
        Optional<Invoice> findTopByInvoiceTypeAndYearOrderByInvoiceNumberDesc(InvoiceType type, Integer year);

        @Query(value = "SELECT pg_advisory_xact_lock(hashtext(:lockKey))", nativeQuery = true)
        Long lockInvoiceNumber(@Param("lockKey") String lockKey);

        /**
         * ⭐ Retourne le DERNIER numéro de facture pour un préfixe + année donnés,
         * SANS filtrer par {@code @Where(is_deleted = false)}.
         * <p>
         * Indispensable pour la génération de numéros : la contrainte UNIQUE
         * {@code (invoice_number, year)} s'applique à TOUTES les lignes de la table,
         * y compris celles logiquement supprimées. On doit donc compter sur la
         * même base que la contrainte.
         * <p>
         * Le filtrage par préfixe ({@code FV-2026-%}) garantit qu'on reste sur la
         * même séquence (type + année) sans dépendre du mapping enum.
         *
         * @param prefix Préfixe complet, ex: {@code "FV-2026-"}
         * @param year   Année (pour rester aligné sur la contrainte composite)
         * @return le dernier numéro, ou {@link Optional#empty()} si aucun
         */
        @Query(value = "SELECT invoice_number FROM sfe_invoices " +
                       "WHERE invoice_number LIKE CONCAT(:prefix, '%') " +
                       "AND year = :year " +
                       "ORDER BY invoice_number DESC " +
                       "LIMIT 1",
               nativeQuery = true)
        Optional<String> findLastInvoiceNumberByPrefixAndYear(@Param("prefix") String prefix,
                                                              @Param("year") Integer year);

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
         */
        @Query("SELECT i FROM Invoice i WHERE i.taxpayer.id = :taxpayerId AND i.issueDateTime BETWEEN :start AND :end AND i.deleted = false")
        List<Invoice> findByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(
                @Param("taxpayerId") UUID taxpayerId,
                @Param("start") LocalDateTime start,
                @Param("end") LocalDateTime end);

        /**
         * Compte le nombre de factures d'un contribuable sur une période donnée,
         * excluant celles supprimées logiquement.
         */
        @Query("SELECT COUNT(i) FROM Invoice i WHERE i.taxpayer.id = :taxpayerId AND i.issueDateTime BETWEEN :start AND :end AND i.deleted = false")
        long countByTaxpayerIdAndIssueDateTimeBetweenAndDeletedFalse(
                @Param("taxpayerId") UUID taxpayerId,
                @Param("start") LocalDateTime start,
                @Param("end") LocalDateTime end);

        /**
         * Récupère les factures d'un contribuable sur une période donnée, triées par date,
         * excluant celles supprimées logiquement.
         */
        @Query("SELECT i FROM Invoice i WHERE i.taxpayer.id = :taxpayerId AND i.issueDateTime BETWEEN :start AND :end AND i.deleted = false ORDER BY i.issueDateTime ASC")
        List<Invoice> findByTaxpayerIdAndIssueDateTimeBetweenOrderByIssueDateTimeAsc(
                @Param("taxpayerId") UUID taxpayerId,
                @Param("start") LocalDateTime start,
                @Param("end") LocalDateTime end);

        /**
         * Récupère les factures d'un type donné pour un contribuable sur une période,
         * excluant celles supprimées logiquement.
         */
        @Query("SELECT i FROM Invoice i WHERE i.taxpayer.id = :taxpayerId AND i.invoiceType = :invoiceType AND i.issueDateTime BETWEEN :start AND :end AND i.deleted = false")
        List<Invoice> findByTaxpayerIdAndInvoiceTypeAndIssueDateTimeBetweenAndDeletedFalse(
                @Param("taxpayerId") UUID taxpayerId,
                @Param("invoiceType") InvoiceType invoiceType,
                @Param("start") LocalDateTime start,
                @Param("end") LocalDateTime end);
}
