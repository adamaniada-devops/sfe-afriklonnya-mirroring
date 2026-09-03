package com.afriklonnya.sfe.dev.backend.configs.initializers;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
@RequiredArgsConstructor
public class CustomDataInitializer implements CommandLineRunner {

    private final PermissionInitializer permissionInitializer;
    private final GlobalProfileUserInitializer globalProfileUserInitializer;
    private final TaxpayerOnboardingInitializer taxpayerOnboardingInitializer;

    private final TaxGroupInitializer taxGroupInitializer;
    private final WithholdingTaxGroupInitializer withholdingTaxGroupInitializer;

    private final PointOfSaleInitializer pointOfSaleInitializer;
    private final CustomerInitializer customerInitializer;

    private final McfConfigInitializer mcfConfigInitializer;
    private final SystemParameterInitializer systemParameterInitializer;
    private final CounterInitializer counterInitializer;

    @Override
    public void run(String... args) throws Exception {
        
        // Initialisation de la sécurité et des données métier
        permissionInitializer.run(args);
        globalProfileUserInitializer.run(args); // profil global + utilisateur global
        taxpayerOnboardingInitializer.run(args); // Crée le contribuable, le profil SUPER_ADMIN_AFRIK_LONNYA_SA et les utilisateurs associés

        // Initialisation des référentiels fiscaux
        taxGroupInitializer.run(args);
        withholdingTaxGroupInitializer.run(args);

        pointOfSaleInitializer.run(args);
        customerInitializer.run(args);
        
        // Initialisation de la configuration MCF (dépend du contribuable)
        mcfConfigInitializer.run(args);

        systemParameterInitializer.run(args);

        counterInitializer.run(args);
    }
}
