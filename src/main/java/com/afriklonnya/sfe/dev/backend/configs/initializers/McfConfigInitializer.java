package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.McfConfig;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.McfConfigRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class McfConfigInitializer {

    private final McfConfigRepository mcfConfigRepository;
    private final TaxpayerRepository taxpayerRepository;

    @Transactional
    public void run(String... args) {
        log.info("Vérification de la configuration MCF par défaut...");

        String defaultIfu = "00012345A";
        Taxpayer taxpayer = taxpayerRepository.findByIfu(defaultIfu)
                .orElseThrow(() -> new IllegalStateException(
                        "Contribuable par défaut (IFU " + defaultIfu + ") introuvable. " +
                        "Veuillez d'abord initialiser les contribuables."));

        if (mcfConfigRepository.findByTaxpayerId(taxpayer.getId()).isEmpty()) {
            McfConfig defaultConfig = McfConfig.builder()
                    .mode("serial")
                    .serialPortName("COM3")
                    .serialBaudRate(115200)
                    .serialDataBits(8)
                    .serialStopBits(1)
                    .serialParity("none")
                    .networkHost("192.168.1.50")
                    .networkPort(8080)
                    .networkTimeoutMs(3000)
                    .taxpayer(taxpayer)
                    .build();

            mcfConfigRepository.save(defaultConfig);
            log.info("Configuration MCF par défaut créée pour {} (mode {})",
                    taxpayer.getTradeName(), defaultConfig.getMode());
        } else {
            log.info("Configuration MCF déjà existante pour {}.", taxpayer.getTradeName());
        }
    }
}
