package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.SystemParameter;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.SystemParameterRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class SystemParameterInitializer {

    private final SystemParameterRepository systemParameterRepository;
    private final TaxpayerRepository taxpayerRepository;

    @Transactional
    public void run(String... args) {
        log.info("Initialisation des paramètres système...");
        taxpayerRepository.findAll().forEach(taxpayer -> {
            initParam(taxpayer, "Z_SEQUENCE", 0);
            initParam(taxpayer, "A_SEQUENCE", 0);
            initParam(taxpayer, "LAST_Z_DATE", null);
            initParam(taxpayer, "LAST_A_DATE", null);
        });
    }

    private void initParam(Taxpayer taxpayer, String key, Integer intVal) {
        if (systemParameterRepository.findByTaxpayerIdAndKey(taxpayer.getId(), key).isEmpty()) {
            SystemParameter param = SystemParameter.builder()
                    .taxpayer(taxpayer)
                    .key(key)
                    .intValue(intVal)
                    .build();
            systemParameterRepository.save(param);
            log.debug("Paramètre système créé : {} pour {}", key, taxpayer.getTradeName());
        }
    }
}
