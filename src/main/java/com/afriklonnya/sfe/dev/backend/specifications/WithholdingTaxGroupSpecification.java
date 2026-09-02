package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.WithholdingTaxGroup;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public class WithholdingTaxGroupSpecification {

    private static final String NAME_FIELD = "name";
    private static final String LABEL_FIELD = "label";
    private static final String TAX_RATE_FIELD = "taxRate";
    private static final String DESCRIPTION_FIELD = "description";

    private WithholdingTaxGroupSpecification() {
        // Private constructor
    }

    /**
     * Construit une Specification pour WithholdingTaxGroup basée sur un terme de recherche et des filtres.
     */
    public static Specification<WithholdingTaxGroup> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);

            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<WithholdingTaxGroup> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(NAME_FIELD)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(LABEL_FIELD)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(DESCRIPTION_FIELD)), likePattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<WithholdingTaxGroup> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) {
            return;
        }

        filters.forEach((key, value) -> {
            if (value != null && !value.toString().trim().isEmpty()) {
                try {
                    switch (key) {
                        case NAME_FIELD -> predicates.add(criteriaBuilder.equal(root.get(NAME_FIELD), value.toString()));
                        case LABEL_FIELD -> predicates.add(criteriaBuilder.equal(root.get(LABEL_FIELD), value.toString()));
                        case DESCRIPTION_FIELD -> predicates.add(criteriaBuilder.equal(root.get(DESCRIPTION_FIELD), value.toString()));
                        case TAX_RATE_FIELD -> {
                            try {
                                BigDecimal rateValue = new BigDecimal(value.toString());
                                predicates.add(criteriaBuilder.equal(root.get(TAX_RATE_FIELD), rateValue));
                            } catch (NumberFormatException e) {
                                log.warn("Valeur de filtre invalide pour le taux de prélèvement: {}", value);
                            }
                        }
                        default -> log.warn("Clé de filtre non supportée: {}", key);
                    }
                } catch (IllegalArgumentException e) {
                    log.warn("Valeur de filtre invalide pour la clé: {}, valeur: {}", key, value);
                }
            }
        });
    }
}
