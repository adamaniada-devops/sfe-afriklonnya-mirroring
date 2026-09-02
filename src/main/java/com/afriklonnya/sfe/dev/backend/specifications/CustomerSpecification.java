package com.afriklonnya.sfe.dev.backend.specifications;

import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.jpa.domain.Specification;
import com.afriklonnya.sfe.dev.backend.entities.Customer;
import com.afriklonnya.sfe.dev.backend.enums.CustomerType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class CustomerSpecification {

    private static final String TAXPAYER_ID = "taxpayer.id";
    private static final String CUSTOMER_TYPE = "customerType";
    private static final String IFU = "ifu";
    private static final String RCCM = "rccm";
    private static final String NAME = "name";
    private static final String COMPANY_NAME = "companyName";
    private static final String ADDRESS = "address";
    private static final String PHONE = "phone";
    private static final String EMAIL = "email";

    private CustomerSpecification() {}

    public static Specification<Customer> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);
            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<Customer> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(NAME)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(COMPANY_NAME)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(IFU)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(RCCM)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(ADDRESS)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(PHONE)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(EMAIL)), likePattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<Customer> root,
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
                        case CUSTOMER_TYPE -> {
                            CustomerType type = CustomerType.valueOf(value.toString().toUpperCase());
                            predicates.add(criteriaBuilder.equal(root.get(CUSTOMER_TYPE), type));
                        }
                        case IFU -> predicates.add(criteriaBuilder.equal(root.get(IFU), value.toString()));
                        case RCCM -> predicates.add(criteriaBuilder.equal(root.get(RCCM), value.toString()));
                        case NAME -> predicates.add(criteriaBuilder.equal(root.get(NAME), value.toString()));
                        case COMPANY_NAME -> predicates.add(criteriaBuilder.equal(root.get(COMPANY_NAME), value.toString()));
                        case ADDRESS -> predicates.add(criteriaBuilder.equal(root.get(ADDRESS), value.toString()));
                        case PHONE -> predicates.add(criteriaBuilder.equal(root.get(PHONE), value.toString()));
                        case EMAIL -> predicates.add(criteriaBuilder.equal(root.get(EMAIL), value.toString()));
                        default -> log.warn("Clé de filtre non supportée: {}", key);
                    }
                } catch (IllegalArgumentException e) {
                    log.warn("Valeur de filtre invalide pour la clé: {}, valeur: {}", key, value);
                }
            }
        });
    }
}
