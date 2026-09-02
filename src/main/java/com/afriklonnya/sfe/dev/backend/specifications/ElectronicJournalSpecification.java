package com.afriklonnya.sfe.dev.backend.specifications;

import com.afriklonnya.sfe.dev.backend.entities.ElectronicJournal;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class ElectronicJournalSpecification {

    private static final String USER_ID = "userId";
    private static final String EVENT_TYPE = "eventType";
    private static final String ENTITY_TYPE = "entityType";
    private static final String ENTITY_ID = "entityId";
    private static final String INVOICE_NUMBER = "invoiceNumber";
    private static final String EVENT_TIMESTAMP = "eventTimestamp";

    private ElectronicJournalSpecification() {
        // Constructeur privé pour empêcher l'instanciation
    }

    // ---------- Méthode principale pour CustomPageableUtils ----------

    /**
     * Construit une Specification pour ElectronicJournal basée sur un terme de recherche et des filtres.
     *
     * @param search  Terme de recherche (recherche dans userId, eventType, invoiceNumber, etc.)
     * @param filters Map des filtres (clé : nom du champ, valeur : valeur à filtrer)
     *                Clés supportées : userId, eventType, entityType, invoiceNumber,
     *                entityId (UUID ou String), fromDate (Instant), toDate (Instant)
     * @return Specification<ElectronicJournal>
     */
    public static Specification<ElectronicJournal> build(String search, Map<String, Object> filters) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Gestion du terme de recherche (recherche textuelle)
            addSearchPredicates(search, root, criteriaBuilder, predicates);

            // Gestion des filtres
            addFilterPredicates(filters, root, criteriaBuilder, predicates);

            return predicates.isEmpty()
                    ? criteriaBuilder.conjunction()
                    : criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    // ---------- Recherche textuelle ----------

    private static void addSearchPredicates(String search,
                                            Root<ElectronicJournal> root,
                                            CriteriaBuilder criteriaBuilder,
                                            List<Predicate> predicates) {
        if (StringUtils.hasText(search)) {
            String likePattern = "%" + search.trim().toLowerCase().replaceAll("[^a-zA-Z0-9\\s]", "") + "%";
            predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(USER_ID)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(EVENT_TYPE)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(ENTITY_TYPE)), likePattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get(INVOICE_NUMBER)), likePattern)
                    // On peut ajouter d'autres champs si besoin
            ));
        }
    }

    // ---------- Filtres (exacts) ----------

    private static void addFilterPredicates(Map<String, Object> filters,
                                            Root<ElectronicJournal> root,
                                            CriteriaBuilder criteriaBuilder,
                                            List<Predicate> predicates) {
        if (filters == null || filters.isEmpty()) {
            return;
        }

        filters.forEach((key, value) -> {
            if (value == null) {
                return;
            }

            try {
                switch (key) {
                    case USER_ID -> addStringPredicate(root, criteriaBuilder, predicates, USER_ID, value.toString());
                    case EVENT_TYPE -> addStringPredicate(root, criteriaBuilder, predicates, EVENT_TYPE, value.toString());
                    case ENTITY_TYPE -> addStringPredicate(root, criteriaBuilder, predicates, ENTITY_TYPE, value.toString());
                    case INVOICE_NUMBER -> addStringPredicate(root, criteriaBuilder, predicates, INVOICE_NUMBER, value.toString());
                    case ENTITY_ID -> {
                        if (value instanceof UUID) {
                            predicates.add(criteriaBuilder.equal(root.get(ENTITY_ID), (UUID) value));
                        } else if (value instanceof String) {
                            try {
                                UUID uuid = UUID.fromString((String) value);
                                predicates.add(criteriaBuilder.equal(root.get(ENTITY_ID), uuid));
                            } catch (IllegalArgumentException e) {
                                log.warn("Valeur entityId invalide (UUID attendu) : {}", value);
                            }
                        } else {
                            log.warn("Type non supporté pour entityId : {}", value.getClass());
                        }
                    }
                    case "fromDate" -> {
                        if (value instanceof Instant) {
                            predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get(EVENT_TIMESTAMP), (Instant) value));
                        } else {
                            log.warn("fromDate doit être de type Instant, reçu : {}", value.getClass());
                        }
                    }
                    case "toDate" -> {
                        if (value instanceof Instant) {
                            predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get(EVENT_TIMESTAMP), (Instant) value));
                        } else {
                            log.warn("toDate doit être de type Instant, reçu : {}", value.getClass());
                        }
                    }
                    default -> log.warn("Clé de filtre non supportée : {}", key);
                }
            } catch (Exception e) {
                log.error("Erreur lors du traitement du filtre {} avec valeur {} : {}", key, value, e.getMessage());
            }
        });
    }

    private static void addStringPredicate(Root<ElectronicJournal> root,
                                           CriteriaBuilder criteriaBuilder,
                                           List<Predicate> predicates,
                                           String field, String value) {
        if (StringUtils.hasText(value)) {
            predicates.add(criteriaBuilder.equal(root.get(field), value.trim()));
        }
    }

    // ---------- Méthodes individuelles pour une utilisation fluide (optionnelles) ----------

    public static Specification<ElectronicJournal> byUserId(String userId) {
        return (root, query, cb) -> {
            if (!StringUtils.hasText(userId)) {
                return cb.conjunction();
            }
            return cb.equal(root.get(USER_ID), userId.trim());
        };
    }

    public static Specification<ElectronicJournal> byEventType(String eventType) {
        return (root, query, cb) -> {
            if (!StringUtils.hasText(eventType)) {
                return cb.conjunction();
            }
            return cb.equal(root.get(EVENT_TYPE), eventType.trim());
        };
    }

    public static Specification<ElectronicJournal> byEntityType(String entityType) {
        return (root, query, cb) -> {
            if (!StringUtils.hasText(entityType)) {
                return cb.conjunction();
            }
            return cb.equal(root.get(ENTITY_TYPE), entityType.trim());
        };
    }

    public static Specification<ElectronicJournal> byInvoiceNumber(String invoiceNumber) {
        return (root, query, cb) -> {
            if (!StringUtils.hasText(invoiceNumber)) {
                return cb.conjunction();
            }
            return cb.equal(root.get(INVOICE_NUMBER), invoiceNumber.trim());
        };
    }

    public static Specification<ElectronicJournal> byInvoiceNumberLike(String invoiceNumber) {
        return (root, query, cb) -> {
            if (!StringUtils.hasText(invoiceNumber)) {
                return cb.conjunction();
            }
            String pattern = "%" + invoiceNumber.trim() + "%";
            return cb.like(root.get(INVOICE_NUMBER), pattern);
        };
    }

    public static Specification<ElectronicJournal> byEntityId(UUID entityId) {
        return (root, query, cb) -> {
            if (entityId == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get(ENTITY_ID), entityId);
        };
    }

    public static Specification<ElectronicJournal> betweenDates(Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get(EVENT_TIMESTAMP), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get(EVENT_TIMESTAMP), to));
            }
            return predicates.isEmpty()
                    ? cb.conjunction()
                    : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @SafeVarargs
    public static Specification<ElectronicJournal> combine(Specification<ElectronicJournal>... specs) {
        Specification<ElectronicJournal> result = Specification.where(null);
        for (Specification<ElectronicJournal> spec : specs) {
            result = result.and(spec);
        }
        return result;
    }
}
