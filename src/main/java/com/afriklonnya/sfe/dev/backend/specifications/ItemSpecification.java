package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.Item;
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
public class ItemSpecification {

    private static final String ITEM_CODE = "itemCode";
    private static final String DESIGNATION = "designation";
    private static final String ITEM_TYPE = "itemType";
    private static final String UNIT_OF_MEASURE = "unitOfMeasure";
    private static final String UNIT_PRICE_HT = "unitPriceHT";
    private static final String DEFAULT_SPECIFIC_TAX = "defaultSpecificTax";
    private static final String STOCK_QUANTITY = "stockQuantity";
    private static final String TAXPAYER_ID = "taxpayerId";   // nouveau

    private ItemSpecification() {
    }

    public static Specification<Item> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            addSearchPredicates(search, root, criteriaBuilder, predicates);
            addFilterPredicates(filters, root, criteriaBuilder, predicates);

            return predicates.isEmpty() ? null : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addSearchPredicates(String search, Root<Item> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (search != null && !search.trim().isEmpty()) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(ITEM_CODE)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(DESIGNATION)), likePattern)
            ));
        }
    }

    private static void addFilterPredicates(Map<String, Object> filters, Root<Item> root,
                                            CriteriaBuilder criteriaBuilder, List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) {
            return;
        }

        filters.forEach((key, value) -> {
            if (value != null && !value.toString().trim().isEmpty()) {
                try {
                    switch (key) {
                        case ITEM_CODE -> predicates.add(criteriaBuilder.equal(root.get(ITEM_CODE), value.toString()));
                        case DESIGNATION -> predicates.add(criteriaBuilder.like(criteriaBuilder.lower(root.get(DESIGNATION)), "%" + value.toString().toLowerCase() + "%"));
                        case ITEM_TYPE -> {
                            try {
                                ItemType itemType = ItemType.valueOf(value.toString().toUpperCase());
                                predicates.add(criteriaBuilder.equal(root.get(ITEM_TYPE), itemType));
                            } catch (IllegalArgumentException e) {
                                log.warn("Type d'article invalide: {}", value);
                            }
                        }
                        case UNIT_OF_MEASURE -> predicates.add(criteriaBuilder.equal(root.get(UNIT_OF_MEASURE), value.toString()));
                        case UNIT_PRICE_HT -> {
                            try { predicates.add(criteriaBuilder.equal(root.get(UNIT_PRICE_HT), new BigDecimal(value.toString()))); }
                            catch (NumberFormatException e) { log.warn("Valeur de prix invalide: {}", value); }
                        }
                        case DEFAULT_SPECIFIC_TAX -> {
                            try { predicates.add(criteriaBuilder.equal(root.get(DEFAULT_SPECIFIC_TAX), new BigDecimal(value.toString()))); }
                            catch (NumberFormatException e) { log.warn("Valeur de taxe spécifique invalide: {}", value); }
                        }
                        case STOCK_QUANTITY -> {
                            try { predicates.add(criteriaBuilder.equal(root.get(STOCK_QUANTITY), new BigDecimal(value.toString()))); }
                            catch (NumberFormatException e) { log.warn("Valeur de quantité invalide: {}", value); }
                        }
                        // ----- Nouveau filtre par taxpayerId -----
                        case TAXPAYER_ID -> {
                            try {
                                UUID taxpayerUuid = UUID.fromString(value.toString());
                                predicates.add(criteriaBuilder.equal(root.get("taxpayer").get("id"), taxpayerUuid));
                            } catch (IllegalArgumentException e) {
                                log.warn("Valeur UUID invalide pour taxpayerId: {}", value);
                            }
                        }
                        // ---------------------------------------
                        default -> log.warn("Clé de filtre non supportée: {}", key);
                    }
                } catch (IllegalArgumentException e) {
                    log.warn("Erreur lors du filtrage pour la clé: {}, valeur: {}", key, value);
                }
            }
        });
    }
}
