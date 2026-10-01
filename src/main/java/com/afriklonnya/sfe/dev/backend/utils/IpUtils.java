package com.afriklonnya.sfe.dev.backend.utils;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Source de vérité <b>unique</b> pour l'extraction de l'adresse IP du client.
 *
 * <p>Utilisée par {@link UserUtils}, par les filtres, et par tous les services
 * qui journalisent un événement. Ne jamais dupliquer cette logique ailleurs.</p>
 *
 * <p>Comportement :</p>
 * <ul>
 *   <li>Parcourt les headers de proxy standards dans l'ordre de priorité
 *       ({@code X-Forwarded-For}, {@code X-Real-IP}, {@code Proxy-Client-IP}, …).</li>
 *   <li>Pour {@code X-Forwarded-For}, prend la <b>première</b> IP (le vrai client,
 *       pas les proxies intermédiaires).</li>
 *   <li>Normalise la valeur (IPv4 mappée IPv6 {@code ::ffff:}, crochets, espaces).</li>
 *   <li>Ne renvoie <b>jamais</b> {@code null} ni {@code "unknown"} :
 *       {@link #UNKNOWN_IP} ({@code 0.0.0.0}) en dernier recours.</li>
 * </ul>
 */
@Slf4j
public final class IpUtils {

    /** Sentinelle retournée lorsqu'aucune IP exploitable n'est trouvée. */
    public static final String UNKNOWN_IP = "0.0.0.0";

    private static final String UNKNOWN = "unknown";
    private static final String LOCALHOST_V4 = "127.0.0.1";
    private static final String LOCALHOST_V6 = "::1";
    private static final String LOCALHOST_V6_LONG = "0:0:0:0:0:0:0:1";

    /** Headers standards posés par les reverse-proxies, ordonnés par priorité. */
    private static final String[] IP_HEADERS = {
            "X-Forwarded-For",
            "X-Real-IP",
            "Proxy-Client-IP",
            "WL-Proxy-Client-IP",
            "HTTP_X_FORWARDED_FOR",
            "HTTP_X_FORWARDED",
            "HTTP_X_CLUSTER_CLIENT_IP",
            "HTTP_CLIENT_IP",
            "HTTP_FORWARDED_FOR",
            "HTTP_FORWARDED",
            "HTTP_VIA",
            "REMOTE_ADDR"
    };

    private IpUtils() {
        // classe utilitaire — pas d'instanciation
    }

    // ══════════════════════════════════════════════════════════════
    // API publique
    // ══════════════════════════════════════════════════════════════

    /**
     * Retourne l'IP du client de la requête HTTP en cours.
     * <b>Ne renvoie jamais {@code null}</b> : {@link #UNKNOWN_IP} en dernier recours.
     *
     * <p>⚠️ Si appelé hors du thread de requête (ex. thread {@code @Async}),
     * aucune requête n'est disponible → renvoie {@link #UNKNOWN_IP}.
     * Il faut donc capturer l'IP <b>avant</b> de basculer en asynchrone
     * (ce que fait déjà {@code ElectronicJournalV1Service.prepareEntry}).</p>
     */
    public static String getClientIp() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) {
            log.debug("Aucune requête HTTP dans le contexte → {}", UNKNOWN_IP);
            return UNKNOWN_IP;
        }
        return extractClientIp(request);
    }

    /** Extrait l'IP depuis un {@link HttpServletRequest} explicite (filtres, tests). */
    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return UNKNOWN_IP;
        }

        for (String header : IP_HEADERS) {
            String value = request.getHeader(header);
            if (!isUsable(value)) {
                continue;
            }
            // X-Forwarded-For peut contenir "client, proxy1, proxy2" → on prend la 1ère.
            String candidate = value.split(",")[0].trim();
            if (isUsable(candidate)) {
                return normalize(candidate);
            }
        }

        String remoteAddr = request.getRemoteAddr();
        return isUsable(remoteAddr) ? normalize(remoteAddr) : UNKNOWN_IP;
    }

    /** Indique si l'IP fournie correspond à un accès local (loopback). */
    public static boolean isLocalhost(String ip) {
        if (ip == null) {
            return false;
        }
        return LOCALHOST_V4.equals(ip)
                || LOCALHOST_V6.equals(ip)
                || LOCALHOST_V6_LONG.equals(ip);
    }

    /** Indique si la valeur est exploitable (non nulle, non vide, différente de "unknown"). */
    public static boolean isUsable(String value) {
        return value != null
                && !value.isBlank()
                && !UNKNOWN.equalsIgnoreCase(value.trim());
    }

    // ══════════════════════════════════════════════════════════════
    // Helpers privés
    // ══════════════════════════════════════════════════════════════

    private static HttpServletRequest getCurrentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes sra) {
            return sra.getRequest();
        }
        return null;
    }

    private static String normalize(String ip) {
        String trimmed = ip.trim();

        // IPv4 mappée en IPv6 : ::ffff:192.168.1.1 → 192.168.1.1
        if (trimmed.startsWith("::ffff:")) {
            trimmed = trimmed.substring(7);
        }

        // Crochets IPv6 : [::1] → ::1
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }

        return trimmed;
    }
}
