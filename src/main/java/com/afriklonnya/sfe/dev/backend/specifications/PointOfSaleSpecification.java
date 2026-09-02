package com.afriklonnya.sfe.dev.backend.specifications;

import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.jpa.domain.Specification;
import com.afriklonnya.sfe.dev.backend.entities.PointOfSale;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class PointOfSaleSpecification {

    private static final String POS_CODE = "posCode";
    private static final String NAME = "name";
    private static final String PHYSICAL_ADDRESS = "physicalAddress";
    private static final String SECTION = "section";
    private static final String BLOCK_NUMBER = "blockNumber";
    private static final String PLOT_NUMBER = "plotNumber";
    private static final String PHONE = "phone";

    private PointOfSaleSpecification() {}

    public static Specification<PointOfSale> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);
            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<PointOfSale> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(NAME)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(POS_CODE)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(PHYSICAL_ADDRESS)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(SECTION)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(BLOCK_NUMBER)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(PLOT_NUMBER)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(PHONE)), likePattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<PointOfSale> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) return;

        filters.forEach((key, value) -> {
            if (value != null && !value.toString().trim().isEmpty()) {
                try {
                    switch (key) {
                        case "taxpayerId" -> {
                            UUID taxpayerId = UUID.fromString(value.toString());
                            predicates.add(criteriaBuilder.equal(root.get("taxpayer").get("id"), taxpayerId));
                        }
                        case POS_CODE -> predicates.add(criteriaBuilder.equal(root.get(POS_CODE), value.toString()));
                        case NAME -> predicates.add(criteriaBuilder.equal(root.get(NAME), value.toString()));
                        case PHYSICAL_ADDRESS -> predicates.add(criteriaBuilder.equal(root.get(PHYSICAL_ADDRESS), value.toString()));
                        case SECTION -> predicates.add(criteriaBuilder.equal(root.get(SECTION), value.toString()));
                        case BLOCK_NUMBER -> predicates.add(criteriaBuilder.equal(root.get(BLOCK_NUMBER), value.toString()));
                        case PLOT_NUMBER -> predicates.add(criteriaBuilder.equal(root.get(PLOT_NUMBER), value.toString()));
                        case PHONE -> predicates.add(criteriaBuilder.equal(root.get(PHONE), value.toString()));
                        default -> log.warn("Clé de filtre non supportée: {}", key);
                    }
                } catch (IllegalArgumentException e) {
                    log.warn("Valeur de filtre invalide pour la clé: {}, valeur: {}", key, value);
                }
            }
        });
    }
}
