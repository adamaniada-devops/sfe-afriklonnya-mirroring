package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.CommentLine;
import jakarta.persistence.criteria.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class CommentLineSpecification {

    private CommentLineSpecification() {}

    public static Specification<CommentLine> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Recherche textuelle sur code, label, content
            if (search != null && !search.trim().isEmpty()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("code")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("label")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("content")), pattern)
                ));
            }

            // Filtres
            if (filters != null && !filters.isEmpty()) {
                filters.forEach((key, value) -> {
                    if (value == null || value.toString().isBlank()) return;
                    try {
                        switch (key) {
                            case "code" -> predicates.add(criteriaBuilder.equal(root.get("code"), value.toString()));
                            case "label" -> predicates.add(criteriaBuilder.like(criteriaBuilder.lower(root.get("label")), "%" + value.toString().toLowerCase() + "%"));
                            case "invoiceId" -> predicates.add(criteriaBuilder.equal(root.get("invoice").get("id"), UUID.fromString(value.toString())));
                            default -> log.warn("Filtre non supporté: {}", key);
                        }
                    } catch (Exception e) {
                        log.warn("Erreur filtre pour {}: {}", key, e.getMessage());
                    }
                });
            }

            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }
}
