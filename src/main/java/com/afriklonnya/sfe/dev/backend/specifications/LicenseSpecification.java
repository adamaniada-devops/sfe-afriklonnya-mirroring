package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.LicenseEntity;
import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public class LicenseSpecification {

    private LicenseSpecification() {}

    public static Specification<LicenseEntity> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Recherche textuelle sur customerName, machineFingerprint
            if (search != null && !search.trim().isEmpty()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get("customerName")), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get("machineFingerprint")), pattern)
                ));
            }

            // Filtres par champs
            if (filters != null) {
                filters.forEach((key, value) -> {
                    if (value != null && !value.toString().trim().isEmpty()) {
                        try {
                            switch (key) {
                                case "customerName" ->
                                    predicates.add(criteriaBuilder.equal(root.get("customerName"), value.toString()));
                                case "machineFingerprint" ->
                                    predicates.add(criteriaBuilder.equal(root.get("machineFingerprint"), value.toString()));
                                case "revoked" ->
                                    predicates.add(criteriaBuilder.equal(root.get("revoked"), Boolean.parseBoolean(value.toString())));
                                case "expiryDate" ->
                                    predicates.add(criteriaBuilder.equal(root.get("expiryDate"), java.time.LocalDate.parse(value.toString())));
                                default -> log.warn("Filtre non supporté pour licence: {}", key);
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
