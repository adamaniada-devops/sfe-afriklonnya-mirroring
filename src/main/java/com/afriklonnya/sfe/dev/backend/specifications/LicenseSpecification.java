package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.LicenseEntity;
import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Spécifications JPA pour l'entité LicenseEntity.
 * Adaptée à la version sans relation Taxpayer (champs embarqués).
 */
@Slf4j
public class LicenseSpecification {

    // Noms des champs (doivent correspondre exactement aux attributs de LicenseEntity)
    private static final String LICENSE_KEY = "licenseKey";
    private static final String TAXPAYER_IFU = "taxpayerIfu";
    private static final String TAXPAYER_NAME = "taxpayerName";
    private static final String REVOKED = "revoked";
    private static final String MAX_USERS = "maxUsers";
    private static final String EXPIRY_DATE = "expiryDate";

    private LicenseSpecification() {
        // Empêche l'instanciation
    }

    /**
     * Construit une Specification<LicenseEntity> à partir d'une recherche globale
     * et d'une map de filtres.
     *
     * @param search  texte recherché dans licenseKey, taxpayerIfu, taxpayerName
     * @param filters map de filtres ; clés supportées :
     *                licenseKey (égalité exacte),
     *                taxpayerIfu (égalité exacte),
     *                taxpayerName (like partiel),
     *                revoked (booléen),
     *                maxUsers (entier),
     *                expiryDate (date exacte, format ISO),
     *                expiryDateFrom (date début),
     *                expiryDateTo (date fin)
     * @return Specification<LicenseEntity>
     */
    public static Specification<LicenseEntity> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Recherche textuelle globale
            if (search != null && !search.trim().isEmpty()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(LICENSE_KEY)), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(TAXPAYER_IFU)), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(TAXPAYER_NAME)), pattern)
                ));
            }

            // Filtres spécifiques
            if (filters != null) {
                filters.forEach((key, value) -> {
                    if (value != null && !value.toString().trim().isEmpty()) {
                        try {
                            switch (key) {
                                case LICENSE_KEY ->
                                    predicates.add(criteriaBuilder.equal(root.get(LICENSE_KEY), value.toString()));
                                case TAXPAYER_IFU ->
                                    predicates.add(criteriaBuilder.equal(root.get(TAXPAYER_IFU), value.toString()));
                                case TAXPAYER_NAME ->
                                    predicates.add(criteriaBuilder.like(
                                        criteriaBuilder.lower(root.get(TAXPAYER_NAME)),
                                        "%" + value.toString().toLowerCase() + "%"
                                    ));
                                case REVOKED ->
                                    predicates.add(criteriaBuilder.equal(root.get(REVOKED),
                                        Boolean.parseBoolean(value.toString())));
                                case MAX_USERS ->
                                    predicates.add(criteriaBuilder.equal(root.get(MAX_USERS),
                                        Integer.parseInt(value.toString())));
                                case EXPIRY_DATE ->
                                    predicates.add(criteriaBuilder.equal(root.get(EXPIRY_DATE),
                                        LocalDate.parse(value.toString())));
                                case "expiryDateFrom" ->
                                    predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get(EXPIRY_DATE),
                                        LocalDate.parse(value.toString())));
                                case "expiryDateTo" ->
                                    predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get(EXPIRY_DATE),
                                        LocalDate.parse(value.toString())));
                                default ->
                                    log.warn("Filtre non supporté pour licence: {}", key);
                            }
                        } catch (Exception e) {
                            log.warn("Valeur de filtre invalide pour {}: {}", key, value);
                        }
                    }
                });
            }

            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }
}
