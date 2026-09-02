package com.afriklonnya.sfe.dev.backend.configs.initializers;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
@RequiredArgsConstructor
public class CustomDataInitializer implements CommandLineRunner {

    private final TaxGroupInitializer taxGroupInitializer;
    private final WithholdingTaxGroupInitializer withholdingTaxGroupInitializer;
    private final PermissionInitializer permissionInitializer;
    private final TaxpayerInitializer taxpayerInitializer;
    private final PointOfSaleInitializer pointOfSaleInitializer;
    private final CustomerInitializer customerInitializer;
    private final ProfileInitializer profileInitializer;
    private final UserInitializer userInitializer;
    private final McfConfigInitializer mcfConfigInitializer;
    private final SystemParameterInitializer systemParameterInitializer;
    private final CounterInitializer counterInitializer;

    @Override
    public void run(String... args) throws Exception {
        // Initialisation des référentiels fiscaux
        taxGroupInitializer.run(args);
        withholdingTaxGroupInitializer.run(args);
        
        // Initialisation de la sécurité et des données métier
        permissionInitializer.run(args);
        taxpayerInitializer.run(args);
        pointOfSaleInitializer.run(args);
        customerInitializer.run(args);
        profileInitializer.run(args);
        userInitializer.run(args);
        
        // Initialisation de la configuration MCF (dépend du contribuable)
        mcfConfigInitializer.run(args);

        systemParameterInitializer.run(args);

        counterInitializer.run(args);
    }
}
