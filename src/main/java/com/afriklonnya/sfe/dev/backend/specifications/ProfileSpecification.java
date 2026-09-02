package com.afriklonnya.sfe.dev.backend.specifications;

import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.jpa.domain.Specification;
import com.afriklonnya.sfe.dev.backend.entities.Profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class ProfileSpecification {

    private static final String NAME = "name";
    private static final String DESCRIPTION = "description";
    private static final String TAXPAYER_ID = "taxpayer.id";
    private static final String PERMISSION_ID = "permissions.id";

    private ProfileSpecification() {}

    public static Specification<Profile> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);
            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<Profile> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(NAME)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(DESCRIPTION)), likePattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<Profile> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) return;

        filters.forEach((key, value) -> {
            if (value != null && !value.toString().trim().isEmpty()) {
                try {
                    switch (key) {
                        case NAME -> predicates.add(criteriaBuilder.equal(root.get(NAME), value.toString()));
                        case DESCRIPTION -> predicates.add(criteriaBuilder.equal(root.get(DESCRIPTION), value.toString()));
                        case "taxpayerId" -> {
                            UUID taxpayerId = UUID.fromString(value.toString());
                            predicates.add(criteriaBuilder.equal(root.get("taxpayer").get("id"), taxpayerId));
                        }
                        case "permissionId" -> {
                            UUID permissionId = UUID.fromString(value.toString());
                            predicates.add(criteriaBuilder.equal(root.join("permissions").get("id"), permissionId));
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
