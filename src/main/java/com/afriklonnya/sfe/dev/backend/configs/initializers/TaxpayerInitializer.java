package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.BankAccount;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.BankAccountRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class TaxpayerInitializer implements CommandLineRunner {

    private final TaxpayerRepository taxpayerRepository;
    private final BankAccountRepository bankAccountRepository;

    @Override
    @Transactional
    public void run(String... args) {
        initializeTaxpayers();
    }

    private void initializeTaxpayers() {
        log.info("Début de l'initialisation des contribuables (Burkina Faso)...");

        List<Taxpayer> defaultTaxpayers = Arrays.asList(
            Taxpayer.builder()
                .tradeName("Afrik Lonnya SA")
                .ifu("00012345A")
                .rccm("BF OUA 2024 B 1234")
                .address("Ouagadougou, Quartier Ouaga 2000")
                .phone("+226 25 30 00 00")
                .email("contact@afriklonnya.bf")
                .taxOffice("Direction des Grandes Entreprises (DGE)")
                .taxRegime("Réel Normal d'Imposition (RNI)")
                .logoUrl("https://exemple.com/logo.png")
                .active(true)
                .bankAccounts(new ArrayList<>())
                .build()
        );

        saveIfAbsent(defaultTaxpayers);
        log.info("Initialisation des contribuables terminée.");
    }

    private void saveIfAbsent(List<Taxpayer> taxpayers) {
        taxpayers.forEach(taxpayer -> {
            try {
                if (!taxpayerRepository.existsByIfu(taxpayer.getIfu())) {
                    List<BankAccount> fictitiousAccounts = createFictitiousBankAccounts(taxpayer);
                    taxpayer.setBankAccounts(fictitiousAccounts);
                    Taxpayer savedTaxpayer = taxpayerRepository.save(taxpayer);
                    log.info("Contribuable Burkina créé : {} (IFU: {}) avec {} compte(s) bancaire(s)",
                            savedTaxpayer.getTradeName(), savedTaxpayer.getIfu(), fictitiousAccounts.size());
                } else {
                    log.debug("Le contribuable {} existe déjà en base.", taxpayer.getTradeName());
                }
            } catch (Exception e) {
                log.error("Erreur lors de l'enregistrement du contribuable {} : {}", taxpayer.getTradeName(), e.getMessage(), e);
            }
        });
    }

    private List<BankAccount> createFictitiousBankAccounts(Taxpayer taxpayer) {
        List<BankAccount> accounts = new ArrayList<>();

        BankAccount account1 = BankAccount.builder()
                .accountNumber("BF123456789")
                .bankName("Bank Of Africa - Burkina Faso")
                .currency("XOF")
                .taxpayer(taxpayer)
                .active(true)
                .build();

        BankAccount account2 = BankAccount.builder()
                .accountNumber("BF987654321")
                .bankName("Ecobank Burkina")
                .currency("EUR")
                .taxpayer(taxpayer)
                .active(true)
                .build();

        accounts.add(account1);
        accounts.add(account2);

        return accounts;
    }
}
