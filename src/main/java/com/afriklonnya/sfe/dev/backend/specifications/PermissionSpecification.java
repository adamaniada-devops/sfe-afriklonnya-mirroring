package com.afriklonnya.sfe.dev.backend.specifications;

import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.jpa.domain.Specification;
import com.afriklonnya.sfe.dev.backend.entities.Permission;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public class PermissionSpecification {

    private static final String NAME_FIELD = "name";
    private static final String DESCRIPTION_FIELD = "description";

    private PermissionSpecification() {
        // Private constructor to prevent instantiation
    }

    /**
     * Construit une Specification pour Permission basée sur un terme de recherche et des filtres.
     *
     * @param search  Terme de recherche (recherche dans name, description)
     * @param filters Map des filtres (clé : nom du champ, valeur : valeur à filtrer)
     * @return Specification<Permission>
     */
    public static Specification<Permission> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Gestion du terme de recherche
            addSearchPredicates(search, root, criteriaBuilder, predicates);

            // Gestion des filtres
            addFilterPredicates(filters, root, criteriaBuilder, predicates);

            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * Ajoute les prédicats pour le terme de recherche à la liste des prédicats.
     */
    private static void addSearchPredicates(String search, Root<Permission> root,
            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(NAME_FIELD)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(DESCRIPTION_FIELD)), likePattern)
            ));
        }
    }

    /**
     * Ajoute les prédicats pour les filtres à la liste des prédicats.
     */
    private static void addFilterPredicates(Map<String, Object> filters, Root<Permission> root,
            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) {
            return;
        }

        filters.forEach((key, value) -> {
            if (value != null && !value.toString().trim().isEmpty()) {
                try {
                    switch (key) {
                        case NAME_FIELD -> predicates.add(criteriaBuilder.equal(root.get(NAME_FIELD), value.toString()));
                        case DESCRIPTION_FIELD -> predicates.add(criteriaBuilder.equal(root.get(DESCRIPTION_FIELD), value.toString()));
                        default -> {
                            // Ignorer ou logger les clés de filtre non supportées
                            log.warn("Clé de filtre non supportée: {}", key);
                        }
                    }
                } catch (IllegalArgumentException e) {
                    // Logger la valeur de filtre invalide
                    log.warn("Valeur de filtre invalide pour la clé: {}, valeur: {}", key, value);
                }
            }
        });
    }
}
