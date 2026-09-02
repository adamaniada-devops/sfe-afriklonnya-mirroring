package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.InvoiceLine;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class InvoiceLineSpecification {

    private static final String INVOICE = "invoice";
    private static final String LINE_NUMBER = "lineNumber";
    private static final String ITEM_CODE = "itemCode";
    private static final String ITEM_DESIGNATION = "itemDesignation";
    private static final String ITEM_TYPE = "itemType";
    private static final String QUANTITY = "quantity";
    private static final String UNIT_PRICE_HT = "unitPriceHT";
    private static final String LINE_AMOUNT_HT = "lineAmountHT";
    private static final String LINE_AMOUNT_TTC = "lineAmountTTC";
    private static final String VAT_RATE = "vatRate";
    private static final String PSVB_RATE = "psvbRate";

    private InvoiceLineSpecification() {
        // Private constructor
    }

    public static Specification<InvoiceLine> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);

            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<InvoiceLine> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(ITEM_CODE)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(ITEM_DESIGNATION)), likePattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<InvoiceLine> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) return;

        filters.forEach((key, value) -> {
            if (value != null && !value.toString().trim().isEmpty()) {
                try {
                    switch (key) {
                        case "invoiceId" -> {
                            UUID invoiceId = UUID.fromString(value.toString());
                            predicates.add(criteriaBuilder.equal(root.get(INVOICE).get("id"), invoiceId));
                        }
                        case LINE_NUMBER -> predicates.add(criteriaBuilder.equal(root.get(LINE_NUMBER), Integer.valueOf(value.toString())));
                        case ITEM_CODE -> predicates.add(criteriaBuilder.equal(root.get(ITEM_CODE), value.toString()));
                        case ITEM_DESIGNATION -> predicates.add(criteriaBuilder.like(criteriaBuilder.lower(root.get(ITEM_DESIGNATION)), "%" + value.toString().toLowerCase() + "%"));
                        case ITEM_TYPE -> {
                            try {
                                ItemType type = ItemType.valueOf(value.toString().toUpperCase());
                                predicates.add(criteriaBuilder.equal(root.get(ITEM_TYPE), type));
                            } catch (IllegalArgumentException e) {
                                log.warn("Type d'article invalide: {}", value);
                            }
                        }
                        case QUANTITY -> {
                            try {
                                predicates.add(criteriaBuilder.equal(root.get(QUANTITY), new BigDecimal(value.toString())));
                            } catch (NumberFormatException e) {
                                log.warn("Quantité invalide: {}", value);
                            }
                        }
                        case UNIT_PRICE_HT -> {
                            try {
                                predicates.add(criteriaBuilder.equal(root.get(UNIT_PRICE_HT), new BigDecimal(value.toString())));
                            } catch (NumberFormatException e) {
                                log.warn("Prix unitaire invalide: {}", value);
                            }
                        }
                        case LINE_AMOUNT_HT, LINE_AMOUNT_TTC, VAT_RATE, PSVB_RATE -> {
                            try {
                                predicates.add(criteriaBuilder.equal(root.get(key), new BigDecimal(value.toString())));
                            } catch (NumberFormatException e) {
                                log.warn("Valeur numérique invalide pour {} : {}", key, value);
                            }
                        }
                        default -> log.warn("Clé de filtre non supportée: {}", key);
                    }
                } catch (IllegalArgumentException e) {
                    log.warn("Erreur lors du filtrage pour la clé: {}, valeur: {}", key, value);
                }
            }
        });
    }
}
