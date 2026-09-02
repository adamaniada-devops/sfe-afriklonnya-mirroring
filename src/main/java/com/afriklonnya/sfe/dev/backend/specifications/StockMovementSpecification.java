package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.StockMovement;
import com.afriklonnya.sfe.dev.backend.enums.StockMovementType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.CriteriaBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class StockMovementSpecification {

    private static final String ITEM = "item";
    private static final String ITEM_CODE = "itemCode";
    private static final String ITEM_DESIGNATION = "designation";
    private static final String MOVEMENT_TYPE = "movementType";
    private static final String REFERENCE = "reference";
    private static final String CREATED_AT = "createdAt";

    private StockMovementSpecification() {
        // Private constructor
    }

    public static Specification<StockMovement> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);

            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<StockMovement> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase() + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(ITEM).get(ITEM_CODE)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(ITEM).get(ITEM_DESIGNATION)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(REFERENCE)), likePattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<StockMovement> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) return;

        filters.forEach((key, value) -> {
            if (value == null || value.toString().trim().isEmpty()) return;

            try {
                switch (key) {
                    case "itemId" -> {
                        UUID itemId = UUID.fromString(value.toString());
                        predicates.add(criteriaBuilder.equal(root.get(ITEM).get("id"), itemId));
                    }
                    case MOVEMENT_TYPE -> {
                        try {
                            StockMovementType type = StockMovementType.valueOf(value.toString().toUpperCase());
                            predicates.add(criteriaBuilder.equal(root.get(MOVEMENT_TYPE), type));
                        } catch (IllegalArgumentException e) {
                            log.warn("Type de mouvement invalide : {}", value);
                        }
                    }
                    case REFERENCE -> predicates.add(criteriaBuilder.equal(root.get(REFERENCE), value.toString()));
                    case "startDate" -> {
                        Instant start = Instant.parse(value.toString());
                        predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get(CREATED_AT), start));
                    }
                    case "endDate" -> {
                        Instant end = Instant.parse(value.toString());
                        predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get(CREATED_AT), end));
                    }
                    default -> log.warn("Clé de filtre non supportée : {}", key);
                }
            } catch (Exception e) {
                log.warn("Erreur lors du filtrage pour la clé : {}, valeur : {}", key, value);
            }
        });
    }
}
