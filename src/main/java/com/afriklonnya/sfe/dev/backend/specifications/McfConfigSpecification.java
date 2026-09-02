package com.afriklonnya.sfe.dev.backend.specifications;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.CriteriaBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;
import com.afriklonnya.sfe.dev.backend.entities.McfConfig;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class McfConfigSpecification {

    private static final String MODE_FIELD = "mode";
    private static final String SERIAL_PORT_NAME_FIELD = "serialPortName";
    private static final String NETWORK_HOST_FIELD = "networkHost";
    private static final String TAXPAYER_ID_FIELD = "taxpayerId";

    private McfConfigSpecification() {}

    public static Specification<McfConfig> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);

            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<McfConfig> root,
                                            CriteriaBuilder cb, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String pattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(cb.or(
                    cb.like(cb.lower(root.get(MODE_FIELD)), pattern),
                    cb.like(cb.lower(root.get(SERIAL_PORT_NAME_FIELD)), pattern),
                    cb.like(cb.lower(root.get(NETWORK_HOST_FIELD)), pattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<McfConfig> root,
                                            CriteriaBuilder cb, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) return;

        filters.forEach((key, value) -> {
            if (value == null || value.toString().trim().isEmpty()) return;
            try {
                switch (key) {
                    case "mode":
                        predicates.add(cb.equal(root.get(MODE_FIELD), value.toString()));
                        break;
                    case "taxpayerId":
                        predicates.add(cb.equal(root.get("taxpayer").get("id"), UUID.fromString(value.toString())));
                        break;
                    case "serialPortName":
                        predicates.add(cb.like(cb.lower(root.get(SERIAL_PORT_NAME_FIELD)), "%" + value.toString().toLowerCase() + "%"));
                        break;
                    case "networkHost":
                        predicates.add(cb.like(cb.lower(root.get(NETWORK_HOST_FIELD)), "%" + value.toString().toLowerCase() + "%"));
                        break;
                    default:
                        log.warn("Unsupported filter key: {}", key);
                }
            } catch (Exception e) {
                log.warn("Invalid filter value for key {}: {}", key, value);
            }
        });
    }
}
