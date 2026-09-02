package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.Invoice;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import jakarta.persistence.criteria.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class InvoiceSpecification {

    private InvoiceSpecification() {}

    public static Specification<Invoice> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Recherche textuelle sur invoiceNumber, operatorName, etc.
            if (search != null && !search.trim().isEmpty()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("invoiceNumber")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("operatorName")), pattern)
                ));
            }

            // Filtres
            if (filters != null && !filters.isEmpty()) {
                filters.forEach((key, value) -> {
                    if (value == null || value.toString().isBlank()) return;
                    try {
                        switch (key) {
                            case "invoiceNumber" -> predicates.add(criteriaBuilder.equal(root.get("invoiceNumber"), value.toString()));
                            case "year" -> predicates.add(criteriaBuilder.equal(root.get("year"), Integer.valueOf(value.toString())));
                            case "invoiceType" -> predicates.add(criteriaBuilder.equal(root.get("invoiceType"), InvoiceType.valueOf(value.toString())));
                            case "status" -> predicates.add(criteriaBuilder.equal(root.get("status"), InvoiceStatus.valueOf(value.toString())));
                            case "taxpayerId" -> predicates.add(criteriaBuilder.equal(root.get("taxpayer").get("id"), UUID.fromString(value.toString())));
                            case "pointOfSaleId" -> predicates.add(criteriaBuilder.equal(root.get("pointOfSale").get("id"), UUID.fromString(value.toString())));
                            case "customerId" -> predicates.add(criteriaBuilder.equal(root.get("customer").get("id"), UUID.fromString(value.toString())));
                            case "issueDateFrom" -> predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("issueDateTime"), LocalDateTime.parse(value.toString())));
                            case "issueDateTo" -> predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("issueDateTime"), LocalDateTime.parse(value.toString())));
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
