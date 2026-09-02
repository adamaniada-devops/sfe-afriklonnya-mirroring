package com.afriklonnya.sfe.dev.backend.dtos.stats;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StatsResponse {

    // Compteurs principaux
    private long totalUsers;
    private long totalPointsOfSale;
    private long totalCustomers;
    private long totalInvoices;
    private long totalTaxpayers;
    private long totalItems;
    private long totalBankAccounts;
    private long totalPayments;
    private long totalLicenses;
    private long totalProfiles;
    private long totalPermissions;
    private long totalStockMovements;
    private long totalTaxGroups;
    private long totalWithholdingTaxGroups;
    private long totalElectronicJournalEntries;

    // Agrégats financiers (basés sur les factures)
    private BigDecimal totalRevenue;   // somme de totalTTC
    private BigDecimal totalVAT;       // somme de totalVAT

    // Répartition des factures par statut
    private Map<String, Long> invoicesByStatus;

    // Indicateurs supplémentaires si nécessaire (ex: stock total)
    private BigDecimal totalStockQuantity; // somme des stockQuantity des articles
}
