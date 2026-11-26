/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-11-26 10:16:50
 * @LastEditTime: 2026-11-26 10:17:59
 * @LastEditors: NIADA Adama
 * @Description: 
 */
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
    private final TaxGroupInitializer taxGroupInitializer;
    private final WithholdingTaxGroupInitializer withholdingTaxGroupInitializer;
    private final GlobalProfileUserInitializer globalProfileUserInitializer;
    private final TaxpayerOnboardingInitializer taxpayerOnboardingInitializer;
    private final SeedInvoiceInitializer seedInvoiceInitializer;

    @Override
    public void run(String... args) throws Exception {

        // 1. Sécurité : permissions (référentiel de base, aucune dépendance)
        permissionInitializer.run(args);

        // 2. Référentiels fiscaux (nécessaires AVANT l'onboarding : articles + facture brouillon)
        taxGroupInitializer.run(args);              // Groupes de TVA (A, B, C, ...)
        withholdingTaxGroupInitializer.run(args);   // Groupes PSVB (A, B, C, D)

        // 3. Profil global + utilisateur global (indépendant du contribuable)
        // globalProfileUserInitializer.run(args);

        // 4. Onboarding contribuable : dépend des permissions, TVA et PSVB
        //    (crée le contribuable, le profil SUPER_ADMIN_AFRIK_LONNYA_SA,
        //     les utilisateurs, PDV, clients, MCF, params, compteurs,
        //     articles + stocks)
        taxpayerOnboardingInitializer.run(args);

        // 5. Factures de démonstration (seed) : désactivé. Décommenter pour réinitialiser.
        // seedInvoiceInitializer.run();
    }
}
