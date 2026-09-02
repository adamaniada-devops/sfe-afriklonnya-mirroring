package com.afriklonnya.sfe.dev.backend.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.stream.Collectors;

public class CustomPageableUtils {

    // Constantes pour les valeurs par défaut
    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_UNPAGED_SIZE = 1000;
    private static final String DEFAULT_SORT_FIELD = "id";
    private static final Sort.Direction DEFAULT_SORT_DIRECTION = Sort.Direction.DESC;

    // CORRECTION ICI : Définition correcte du pattern et utilisation de (?i) pour ignorer la casse
    // Format attendu : "champ,direction" ou "objet.champ, direction" (avec espaces optionnels)
    private static final String SORT_PATTERN = "^[a-zA-Z0-9_.]+,\\s*(?i)(asc|desc)$";

    private static final Logger log = LoggerFactory.getLogger(CustomPageableUtils.class);

    private CustomPageableUtils() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Crée un Pageable avec validation et valeurs par défaut
     */
    public static Pageable buildPageable(Integer page, Integer size, String[] sort) {
        int pageNumber = validatePage(page);
        int pageSize = validateSize(size);

        if (shouldReturnUnpaged(page, size, sort)) {
            return PageRequest.of(0, Math.min(pageSize, MAX_UNPAGED_SIZE),
                    createDefaultSort());
        }

        Sort sortObj = createSort(sort);
        return PageRequest.of(pageNumber, pageSize, sortObj);
    }

    /**
     * Crée un Pageable avec un tri personnalisé
     */
    public static Pageable buildPageable(Integer page, Integer size, Sort sort) {
        int pageNumber = validatePage(page);
        int pageSize = validateSize(size);

        return PageRequest.of(pageNumber, pageSize,
                sort != null ? sort : createDefaultSort());
    }

    private static int validatePage(Integer page) {
        if (page == null) {
            return DEFAULT_PAGE;
        }
        return Math.max(page, 0);
    }

    private static int validateSize(Integer size) {
        if (size == null) {
            return DEFAULT_SIZE;
        }
        return Math.max(1, Math.min(size, MAX_UNPAGED_SIZE));
    }

    private static boolean shouldReturnUnpaged(Integer page, Integer size, String[] sort) {
        return page == null && size == null && (sort == null || sort.length == 0);
    }

    private static Sort createSort(String[] sort) {
        if (sort == null || sort.length == 0) {
            return createDefaultSort();
        }

        return Sort.by(Arrays.stream(sort)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .filter(CustomPageableUtils::isValidSort)
                .map(CustomPageableUtils::parseSortOrder)
                .toList());
    }

    private static Sort createDefaultSort() {
        return Sort.by(DEFAULT_SORT_DIRECTION, DEFAULT_SORT_FIELD);
    }

    /**
     * Valide le format du tri.
     * CORRECTION : Utilise maintenant la constante SORT_PATTERN au lieu d'une string en dur.
     */
    private static boolean isValidSort(String sort) {
        return sort != null && sort.matches(SORT_PATTERN);
    }

    private static Sort.Order parseSortOrder(String sort) {
        String[] parts = sort.split(",", 2);
        String field = parts[0].trim();
        Sort.Direction direction = Sort.Direction.fromString(parts[1].trim());
        return new Sort.Order(direction, field);
    }

    @FunctionalInterface
    public interface SpecificationBuilder<T> {
        Specification<T> build(String search, Map<String, Object> filters);
    }

    public static <T> Specification<T> buildSpecification(
            String search,
            Map<String, Object> filters,
            SpecificationBuilder<T> specificationBuilder) {

        if (specificationBuilder == null) {
            return (root, query, criteriaBuilder) -> null;
        }

        return specificationBuilder.build(
                StringUtils.hasText(search) ? search.trim() : null,
                filters != null ? filters : Collections.emptyMap()
        );
    }

    public static Map<String, Object> parseFilters(String[] filterPairs) {
        if (filterPairs == null || filterPairs.length == 0) {
            return Collections.emptyMap();
        }

        return Arrays.stream(filterPairs)
                .filter(StringUtils::hasText)
                .map(pair -> pair.split(",", 2))
                .filter(parts -> parts.length == 2 && StringUtils.hasText(parts[0]))
                .collect(Collectors.toMap(
                        parts -> parts[0].trim(),
                        parts -> parseFilterValue(parts[1]),
                        (v1, v2) -> v2
                ));
    }

    private static Object parseFilterValue(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }

        String trimmed = value.trim();

        if ("true".equalsIgnoreCase(trimmed)) return true;
        if ("false".equalsIgnoreCase(trimmed)) return false;

        try {
            if (trimmed.contains(".")) {
                return Double.parseDouble(trimmed);
            }
            return Long.parseLong(trimmed);
        } catch (NumberFormatException e) {
            log.debug("Filter value '{}' is not a number, using as string", trimmed);
            return trimmed;
        }
    }

    public static Pageable extractPageableFromParams(Map<String, String> params) {
        Integer page = parseInteger(params.get("page"));
        Integer size = parseInteger(params.get("size"));

        String[] sort = null;
        if (params.containsKey("sort")) {
            sort = new String[]{params.get("sort")};
        }

        return buildPageable(page, size, sort);
    }

    private static Integer parseInteger(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
