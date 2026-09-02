package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.PointOfSale;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.PointOfSaleRepository;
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
public class PointOfSaleInitializer {

    private final PointOfSaleRepository pointOfSaleRepository;
    private final TaxpayerRepository taxpayerRepository;

    @Transactional
    public void run(String... args) {
        initializePointsOfSale();
    }

    private void initializePointsOfSale() {
        log.info("Début de l'initialisation des points de vente...");

        Taxpayer taxpayer = taxpayerRepository.findByIfu("00012345A")
                .orElseThrow(() -> new IllegalStateException("Contribuable avec IFU 00012345A non trouvé."));

        List<PointOfSale> defaultPointsOfSale = Arrays.asList(
                buildPointOfSale(taxpayer, "Boutique Centrale Ouaga 2000", "BOUTIQUE_CENTRALE",
                        "Ouagadougou, Avenue Kwamé Nkrumah, face à la BCEAO",
                        "1234", "056", "0789", "+226 70 12 34 56"),
                buildPointOfSale(taxpayer, "Dépôt Rapidité - Pissy", "D_P_T_RAPIDIT_PISSY",
                        "Ouagadougou, Secteur 27, Pissy, rue de l'industrialisation",
                        "5678", "123", "4567", "+226 70 98 76 54"),
                buildPointOfSale(taxpayer, "Boutique Zogona Express", "BOUTIQUE_ZOGONA_EXPRESS",
                        "Ouagadougou, Zogona, près du marché",
                        "9012", "789", "1234", "+226 75 44 33 22")
        );

        saveIfAbsent(defaultPointsOfSale);
        log.info("Initialisation des points de vente terminée.");
    }

    private PointOfSale buildPointOfSale(Taxpayer taxpayer, String name, String posCode, String address, String section, String block, String plot, String phone) {
        return PointOfSale.builder()
                .taxpayer(taxpayer)
                .name(name)
                .posCode(posCode)
                .physicalAddress(address)
                .section(section)
                .blockNumber(block)
                .plotNumber(plot)
                .phone(phone)
                .active(true)
                .build();
    }

    private void saveIfAbsent(List<PointOfSale> pointsOfSale) {
        pointsOfSale.forEach(pos -> {
            try {
                // Vérifier si un point de vente actif (non supprimé) existe déjà
                boolean existsActive = pointOfSaleRepository.existsByTaxpayerIdAndPosCode(
                        pos.getTaxpayer().getId(),
                        pos.getPosCode()
                );
                if (existsActive) {
                    log.info("Point de vente existe déjà : {} (Code: {}) - Ignoré", pos.getName(), pos.getPosCode());
                    return;
                }
                // Tenter la création (si un enregistrement supprimé existe, la contrainte unique échouera)
                pointOfSaleRepository.save(pos);
                log.info("Point de vente créé : {} (Code: {})", pos.getName(), pos.getPosCode());
            } catch (Exception e) {
                // Capture silencieuse des erreurs de duplication ou autres
                log.warn("Impossible d'initialiser le point de vente {} (Code: {}) : {}", pos.getName(), pos.getPosCode(), e.getMessage());
            }
        });
    }
}
