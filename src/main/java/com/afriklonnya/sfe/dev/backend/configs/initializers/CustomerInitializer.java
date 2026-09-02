package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.Customer;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.enums.CustomerType;
import com.afriklonnya.sfe.dev.backend.repositories.CustomerRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class CustomerInitializer {

    private final CustomerRepository customerRepository;
    private final TaxpayerRepository taxpayerRepository;

    @Transactional
    public void run(String... args) {
        initializeCustomers();
    }

    private void initializeCustomers() {
        log.info("Début de l'initialisation des clients...");

        // Récupérer le contribuable existant (Afrik Lonnya SA)
        Taxpayer taxpayer = taxpayerRepository.findByIfu("00012345A")
                .orElseThrow(() -> new IllegalStateException(
                        "Contribuable avec IFU 00012345A non trouvé. Veuillez exécuter TaxpayerInitializer d'abord."));

        List<Customer> defaultCustomers = Arrays.asList(
                // 1. Client type CC (Client comptant) - IFU non requis
                Customer.builder()
                        .taxpayer(taxpayer)
                        .customerType(CustomerType.CC)
                        .name("Client comptant - Marché de Sankaryaré")
                        .address("Ouagadougou, Marché de Sankaryaré")
                        .phone("+226 70 11 22 33")
                        .email("comptant@sankaryare.bf")
                        .active(true)
                        .build(),

                // 2. Client type PM (Personne morale) - IFU obligatoire
                Customer.builder()
                        .taxpayer(taxpayer)
                        .customerType(CustomerType.PM)
                        .ifu("00098765B")
                        .rccm("BF OUA 2023 B 5678")
                        .name("Société BIM SARL")
                        .companyName("BIM SARL")
                        .address("Ouagadougou, Zone industrielle Kossodo")
                        .phone("+226 25 40 50 60")
                        .email("contact@bim.bf")
                        .active(true)
                        .build(),

                // 3. Client type PP (Personne physique) - IFU non requis
                Customer.builder()
                        .taxpayer(taxpayer)
                        .customerType(CustomerType.PP)
                        .name("Moussa Diallo")
                        .ifu("00123456C")
                        .address("Bobo-Dioulasso, Secteur 3, rue de la Liberté")
                        .phone("+226 70 55 66 77")
                        .email("moussa.diallo@email.bf")
                        .active(true)
                        .build(),

                // 4. Client type PC (Personne physique commerçant) - IFU obligatoire
                Customer.builder()
                        .taxpayer(taxpayer)
                        .customerType(CustomerType.PC)
                        .ifu("00112233D")
                        .rccm("BF KAY 2022 B 9876")
                        .name("Aminata Sawadogo")
                        .companyName("Sawadogo Import-Export")
                        .address("Ouagadougou, Dapoya, Rue du Commerce")
                        .phone("+226 75 88 99 00")
                        .email("aminata.sawadogo@import.bf")
                        .active(true)
                        .build()
        );

        saveIfAbsent(defaultCustomers);
        log.info("Initialisation des clients terminée.");
    }

    private void saveIfAbsent(List<Customer> customers) {
        customers.forEach(customer -> {
            try {
                // Vérifier s'il existe déjà par IFU (pour les types où IFU est présent)
                boolean exists = false;
                if (customer.getIfu() != null && !customer.getIfu().isEmpty()) {
                    exists = customerRepository.existsByIfu(customer.getIfu());
                } else if (customer.getRccm() != null && !customer.getRccm().isEmpty()) {
                    exists = customerRepository.existsByRccm(customer.getRccm());
                } else {
                    // Fallback: vérifier par nom + type + contribuable (peu fiable, mais au cas où)
                    // On peut aussi ne pas faire de vérification et laisser la contrainte unique gérer
                    // On vérifie simplement que le même nom n'existe pas pour ce contribuable
                    exists = customerRepository.findByTaxpayerId(customer.getTaxpayer().getId())
                            .stream()
                            .anyMatch(c -> c.getName().equalsIgnoreCase(customer.getName())
                                    && c.getCustomerType() == customer.getCustomerType());
                }

                if (!exists) {
                    customerRepository.save(customer);
                    log.info("Client créé : {} (Type: {})", customer.getName(), customer.getCustomerType());
                } else {
                    log.debug("Client {} (Type: {}) existe déjà.", customer.getName(), customer.getCustomerType());
                }
            } catch (Exception e) {
                log.error("Erreur lors de la création du client {} : {}", customer.getName(), e.getMessage(), e);
            }
        });
    }
}
