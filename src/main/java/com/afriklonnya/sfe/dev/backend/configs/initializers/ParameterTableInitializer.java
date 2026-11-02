package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.services.v1.ParameterTableService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Initialise les tableaux de paramétrage officiels (spec §2.35) avant les autres initialisations.
 * Idempotent : ne modifie pas les libellés ou états déjà configurés.
 */
@Component
@Order(0)
@RequiredArgsConstructor
public class ParameterTableInitializer implements CommandLineRunner {

    private final ParameterTableService parameterTableService;

    @Override
    public void run(String... args) {
        parameterTableService.seedOfficialEntries();
    }
}
