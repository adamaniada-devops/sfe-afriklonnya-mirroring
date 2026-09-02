package com.afriklonnya.sfe.dev.backend.specifications;

import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.jpa.domain.Specification;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public class TaxpayerSpecification {

    // Noms des champs
    private static final String TRADE_NAME = "tradeName";
    private static final String IFU = "ifu";
    private static final String RCCM = "rccm";
    private static final String ADDRESS = "address";
    private static final String PHONE = "phone";
    private static final String EMAIL = "email";
    private static final String TAX_OFFICE = "taxOffice";
    private static final String TAX_REGIME = "taxRegime";

    private TaxpayerSpecification() {
        // Private constructor to prevent instantiation
    }

    /**
     * Construit une Specification pour Taxpayer basée sur un terme de recherche et des filtres.
     */
    public static Specification<Taxpayer> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);

            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<Taxpayer> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(TRADE_NAME)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(IFU)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(RCCM)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(ADDRESS)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(PHONE)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(EMAIL)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(TAX_OFFICE)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(TAX_REGIME)), likePattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<Taxpayer> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) {
            return;
        }

        filters.forEach((key, value) -> {
            if (value != null && !value.toString().trim().isEmpty()) {
                try {
                    switch (key) {
                        case TRADE_NAME -> predicates.add(criteriaBuilder.equal(root.get(TRADE_NAME), value.toString()));
                        case IFU -> predicates.add(criteriaBuilder.equal(root.get(IFU), value.toString()));
                        case RCCM -> predicates.add(criteriaBuilder.equal(root.get(RCCM), value.toString()));
                        case ADDRESS -> predicates.add(criteriaBuilder.equal(root.get(ADDRESS), value.toString()));
                        case PHONE -> predicates.add(criteriaBuilder.equal(root.get(PHONE), value.toString()));
                        case EMAIL -> predicates.add(criteriaBuilder.equal(root.get(EMAIL), value.toString()));
                        case TAX_OFFICE -> predicates.add(criteriaBuilder.equal(root.get(TAX_OFFICE), value.toString()));
                        case TAX_REGIME -> predicates.add(criteriaBuilder.equal(root.get(TAX_REGIME), value.toString()));
                        default -> log.warn("Clé de filtre non supportée: {}", key);
                    }
                } catch (IllegalArgumentException e) {
                    log.warn("Valeur de filtre invalide pour la clé: {}, valeur: {}", key, value);
                }
            }
        });
    }
}
