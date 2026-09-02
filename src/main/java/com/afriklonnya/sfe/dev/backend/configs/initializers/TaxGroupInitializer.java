package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.TaxGroup;
import com.afriklonnya.sfe.dev.backend.repositories.TaxGroupRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class TaxGroupInitializer {

    private final TaxGroupRepository taxGroupRepository;

    // Constante pour éviter la duplication (SonarQube S1192)
    private static final String TVA_REGIME_DEROGATOIRE = "TVA régime dérogatoire";

    @Transactional
    public void run(String... args) {
        initializeTaxGroups();
    }

    private void initializeTaxGroups() {
        log.info("Initialisation des groupes de taxation (TVA)...");

        List<TaxGroupData> groups = List.of(
            new TaxGroupData("Groupe A", "A", "Exonéré", 0.0),
            new TaxGroupData("Groupe B", "B", "TVA taxable 1", 18.0),
            new TaxGroupData("Groupe C", "C", "TVA taxable 2", 10.0),
            new TaxGroupData("Groupe D", "D", "Exportation de produits taxables", 0.0),
            new TaxGroupData("Groupe E", "E", TVA_REGIME_DEROGATOIRE, 0.0),
            new TaxGroupData("Groupe F", "F", TVA_REGIME_DEROGATOIRE, 18.0),
            new TaxGroupData("Groupe G", "G", TVA_REGIME_DEROGATOIRE, 10.0),
            new TaxGroupData("Groupe H", "H", "Régime synthétique", 0.0),
            new TaxGroupData("Groupe I", "I", "Consignation d'emballage", 0.0),
            new TaxGroupData("Groupe J", "J", "Dépôts, garantie et caution", 0.0),
            new TaxGroupData("Groupe K", "K", "Débours", 0.0),
            new TaxGroupData("Groupe L", "L", "TDT - Taxe de développement touristique", 10.0),
            new TaxGroupData("Groupe M", "M", "Taxe de séjour hôtelier perçue par les communes", 10.0),
            new TaxGroupData("Groupe N", "N", "PBA - Droits fixes en fonction de la destination et de la classe", 0.0),
            new TaxGroupData("Groupe O", "O", "Réservé", 0.0),
            new TaxGroupData("Groupe P", "P", "Réservé", 0.0)
        );

        for (TaxGroupData data : groups) {
            createTaxGroupIfNotExists(data);
        }
    }

    private void createTaxGroupIfNotExists(TaxGroupData data) {
        if (!taxGroupRepository.existsByLabel(data.label())) {
            TaxGroup taxGroup = TaxGroup.builder()
                    .name(data.name())
                    .label(data.label())
                    .description(data.description())
                    .vatRate(BigDecimal.valueOf(data.rate()))
                    .build();
            
            taxGroupRepository.save(taxGroup);
            log.debug("Groupe de taxation '{}' créé.", data.label());
        }
    }

    private record TaxGroupData(String name, String label, String description, double rate) {}
}
