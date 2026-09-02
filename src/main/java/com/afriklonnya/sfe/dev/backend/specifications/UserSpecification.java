package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.User;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class UserSpecification {

    private static final String FIRST_NAME = "firstName";
    private static final String LAST_NAME = "lastName";
    private static final String USERNAME = "username";
    private static final String EMAIL = "email";
    private static final String PHONE = "phone";
    private static final String PROFILE_ID = "profile.id";

    private UserSpecification() {}

    public static Specification<User> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);
            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<User> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s@.]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(FIRST_NAME)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(LAST_NAME)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(USERNAME)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(EMAIL)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(PHONE)), likePattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<User> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) return;

        filters.forEach((key, value) -> {
            if (value != null && !value.toString().trim().isEmpty()) {
                try {
                    switch (key) {
                        case FIRST_NAME -> predicates.add(criteriaBuilder.equal(root.get(FIRST_NAME), value.toString()));
                        case LAST_NAME -> predicates.add(criteriaBuilder.equal(root.get(LAST_NAME), value.toString()));
                        case USERNAME -> predicates.add(criteriaBuilder.equal(root.get(USERNAME), value.toString()));
                        case EMAIL -> predicates.add(criteriaBuilder.equal(root.get(EMAIL), value.toString()));
                        case PHONE -> predicates.add(criteriaBuilder.equal(root.get(PHONE), value.toString()));
                        case "profileId" -> {
                            UUID profileId = UUID.fromString(value.toString());
                            predicates.add(criteriaBuilder.equal(root.get("profile").get("id"), profileId));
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
