package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.WithholdingTaxGroup;
import com.afriklonnya.sfe.dev.backend.repositories.WithholdingTaxGroupRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class WithholdingTaxGroupInitializer {

    private final WithholdingTaxGroupRepository withholdingTaxGroupRepository;

    private static final String PSVB_DEROGATION = "PSVB dérogation";

    @Transactional
    public void run(String... args) {
        initializeWithholdingTaxGroups();
    }

    private void initializeWithholdingTaxGroups() {
        log.info("Initialisation des groupes de prélèvement PSVB...");

        List<WithholdingData> groups = List.of(
            new WithholdingData("Groupe A", "A", "PSVB droit commun", 2.0),
            new WithholdingData("Groupe B", "B", PSVB_DEROGATION, 1.0),
            new WithholdingData("Groupe C", "C", PSVB_DEROGATION, 0.2),
            new WithholdingData("Groupe D", "D", "PSVB réservé", 0.0)
        );

        for (WithholdingData data : groups) {
            createIfNotExists(data);
        }
    }

    private void createIfNotExists(WithholdingData data) {
        if (!withholdingTaxGroupRepository.existsByLabel(data.label())) {
            WithholdingTaxGroup group = WithholdingTaxGroup.builder()
                    .name(data.name())
                    .label(data.label())
                    .description(data.description())
                    .taxRate(BigDecimal.valueOf(data.rate()))
                    .build();
            
            withholdingTaxGroupRepository.save(group);
            log.debug("Groupe PSVB '{}' créé avec un taux de {}%.", data.label(), data.rate());
        }
    }

    private record WithholdingData(String name, String label, String description, double rate) {}
}
