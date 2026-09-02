package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.stats.StatsResponse;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StatsV1Service {

    private final UserRepository userRepository;
    private final PointOfSaleRepository pointOfSaleRepository;
    private final CustomerRepository customerRepository;
    private final InvoiceRepository invoiceRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ItemRepository itemRepository;
    private final BankAccountRepository bankAccountRepository;
    private final PaymentRepository paymentRepository;
    private final LicenseRepository licenseRepository;
    private final ProfileRepository profileRepository;
    private final PermissionRepository permissionRepository;
    private final StockMovementRepository stockMovementRepository;
    private final TaxGroupRepository taxGroupRepository;
    private final WithholdingTaxGroupRepository withholdingTaxGroupRepository;
    private final ElectronicJournalRepository electronicJournalRepository;

    public StatsResponse getGlobalStats() {
        // 1. Compteurs simples
        long users = userRepository.count();
        long pos = pointOfSaleRepository.count();
        long customers = customerRepository.count();
        long invoices = invoiceRepository.count();
        long taxpayers = taxpayerRepository.count();
        long items = itemRepository.count();
        long bankAccounts = bankAccountRepository.count();
        long payments = paymentRepository.count();
        long licenses = licenseRepository.count();
        long profiles = profileRepository.count();
        long permissions = permissionRepository.count();
        long stockMovements = stockMovementRepository.count();
        long taxGroups = taxGroupRepository.count();
        long withholdingTaxGroups = withholdingTaxGroupRepository.count();
        long journalEntries = electronicJournalRepository.count();

        // 2. Agrégats financiers
        BigDecimal totalRevenue = invoiceRepository.sumTotalTTC();
        BigDecimal totalVAT = invoiceRepository.sumTotalVAT();
        if (totalRevenue == null) totalRevenue = BigDecimal.ZERO;
        if (totalVAT == null) totalVAT = BigDecimal.ZERO;

        // 3. Répartition par statut
        Map<String, Long> invoicesByStatus = new HashMap<>();
        List<Object[]> statusCounts = invoiceRepository.countGroupByStatus();
        for (Object[] row : statusCounts) {
            InvoiceStatus status = (InvoiceStatus) row[0];
            Long count = (Long) row[1];
            invoicesByStatus.put(status.name(), count);
        }

        // 4. Stock total (optionnel)
        BigDecimal totalStockQuantity = itemRepository.sumStockQuantity();
        if (totalStockQuantity == null) totalStockQuantity = BigDecimal.ZERO;

        return StatsResponse.builder()
                .totalUsers(users)
                .totalPointsOfSale(pos)
                .totalCustomers(customers)
                .totalInvoices(invoices)
                .totalTaxpayers(taxpayers)
                .totalItems(items)
                .totalBankAccounts(bankAccounts)
                .totalPayments(payments)
                .totalLicenses(licenses)
                .totalProfiles(profiles)
                .totalPermissions(permissions)
                .totalStockMovements(stockMovements)
                .totalTaxGroups(taxGroups)
                .totalWithholdingTaxGroups(withholdingTaxGroups)
                .totalElectronicJournalEntries(journalEntries)
                .totalRevenue(totalRevenue)
                .totalVAT(totalVAT)
                .invoicesByStatus(invoicesByStatus)
                .totalStockQuantity(totalStockQuantity)
                .build();
    }
}
