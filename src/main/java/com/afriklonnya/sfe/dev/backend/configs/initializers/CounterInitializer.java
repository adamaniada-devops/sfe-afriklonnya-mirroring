package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.Counter;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.enums.CounterType;
import com.afriklonnya.sfe.dev.backend.repositories.CounterRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class CounterInitializer {

    private final CounterRepository counterRepository;
    private final TaxpayerRepository taxpayerRepository;

    @Transactional
    public void run(String... args) {
        log.info("Initialisation des compteurs pour tous les contribuables...");
        taxpayerRepository.findAll().forEach(this::initializeCountersForTaxpayer);
    }

    private void initializeCountersForTaxpayer(Taxpayer taxpayer) {
        // Pour chaque type de compteur de facture et le total des transactions
        for (CounterType type : CounterType.values()) {
            if (type.isInvoiceCounter() || type == CounterType.TOTAL_TRANSACTIONS) {
                if (!counterRepository.existsByTaxpayerIdAndCounterType(taxpayer.getId(), type)) {
                    Counter counter = Counter.builder()
                            .taxpayer(taxpayer)
                            .counterType(type)
                            .value(0L)
                            .build();
                    counterRepository.save(counter);
                    log.debug("Compteur {} créé pour {}", type.getCode(), taxpayer.getTradeName());
                }
            }
        }
    }
}
