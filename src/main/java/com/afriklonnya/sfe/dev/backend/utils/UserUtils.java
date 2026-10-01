package com.afriklonnya.sfe.dev.backend.utils;

import com.afriklonnya.sfe.dev.backend.configs.securities.CustomUserDetailsService.UserPrincipal;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Utilitaire pour récupérer les informations de l'utilisateur authentifié.
 *
 * <p><b>IP client</b> : depuis la correction, {@link #getCurrentUserIp()} ne
 * renvoie plus {@code "unknown"} ni {@code null}. Il délègue à
 * {@link IpUtils#getClientIp()} lorsque le {@link ThreadLocal} n'a pas été
 * alimenté (ou l'a été avec une valeur inexploitable).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserUtils {

    private final UserRepository userRepository;

    /**
     * ThreadLocal pour stocker l'adresse IP de la requête courante.
     *
     * <p>Conservé pour compatibilité avec le filtre existant. Toutefois,
     * {@link #getCurrentUserIp()} n'en dépend plus : il tombe sur
     * {@link IpUtils#getClientIp()} si la valeur est absente ou non exploitable.</p>
     */
    private static final ThreadLocal<String> currentIpHolder = new ThreadLocal<>();

    /**
     * Récupère l'ID de l'utilisateur courant.
     */
    public static UUID getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal) {
            return ((UserPrincipal) auth.getPrincipal()).getId();
        }
        return null;
    }

    /**
     * Récupère l'utilisateur courant complet.
     */
    public User getCurrentUser() {
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return null;
        }
        return userRepository.findById(userId).orElse(null);
    }

    /**
     * Récupère le nom d'utilisateur (username) de l'utilisateur courant.
     */
    public String getCurrentUserUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null) {
            return auth.getName();
        }
        return null;
    }

    /**
     * Récupère le nom complet (Prénom NOM) de l'utilisateur courant.
     */
    public String getCurrentUserFullName() {
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return null;
        }

        return userRepository.findById(userId)
                .map(user -> {
                    String firstName = user.getFirstName();
                    String lastName = user.getLastName();
                    if (firstName == null && lastName == null) {
                        return null;
                    }
                    if (firstName == null) {
                        return lastName;
                    }
                    if (lastName == null) {
                        return firstName;
                    }
                    return firstName + " " + lastName.toUpperCase();
                })
                .orElse(null);
    }

    /**
     * Récupère le prénom de l'utilisateur courant.
     */
    public String getCurrentUserFirstName() {
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return null;
        }

        return userRepository.findById(userId)
                .map(User::getFirstName)
                .orElse(null);
    }

    /**
     * Récupère le nom de l'utilisateur courant.
     */
    public String getCurrentUserLastName() {
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return null;
        }

        return userRepository.findById(userId)
                .map(User::getLastName)
                .map(String::toUpperCase)
                .orElse(null);
    }

    /**
     * Récupère l'ID du Taxpayer associé à l'utilisateur courant.
     *
     * <p>Requête scalaire (pas de proxy LAZY) → pas de LazyInitializationException.</p>
     */
    public UUID getCurrentUserTaxpayerId() {
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return null;
        }
        return userRepository.findTaxpayerIdByUserId(userId).orElse(null);
    }

    /**
     * Récupère l'adresse IP de la requête courante.
     *
     * <p><b>Ne renvoie jamais {@code null} ni {@code "unknown"}.</b></p>
     *
     * <p>Ordre de résolution :</p>
     * <ol>
     *   <li>Valeur posée par le filtre HTTP dans {@link #currentIpHolder}
     *       — uniquement si elle est exploitable (ni vide, ni {@code "unknown"}).</li>
     *   <li>Sinon, extraction directe depuis la requête HTTP courante via
     *       {@link IpUtils#getClientIp()} (lit {@code X-Forwarded-For},
     *       {@code X-Real-IP}, etc.).</li>
     *   <li>En dernier recours (hors contexte HTTP, ex. thread {@code @Async}),
     *       {@link IpUtils#UNKNOWN_IP} = {@code "0.0.0.0"}.</li>
     * </ol>
     *
     * <p>⚠️ À appeler <b>avant</b> tout basculement {@code @Async} : le
     * {@code ThreadLocal} et le contexte de requête ne sont pas propagés aux
     * threads asynchrones. Le service {@code ElectronicJournalV1Service}
     * capture déjà l'IP dans {@code EventContext} avant la bascule.</p>
     */
    public String getCurrentUserIp() {
        // 1. Valeur posée par le filtre (si exploitable)
        String fromHolder = currentIpHolder.get();
        if (IpUtils.isUsable(fromHolder)) {
            return fromHolder;
        }

        // 2. Extraction directe depuis la requête HTTP en cours
        return IpUtils.getClientIp();
    }

    /**
     * Définit l'adresse IP de la requête courante (à appeler dans un filtre).
     *
     * <p>Optionnel : {@link #getCurrentUserIp()} sait désormais se débrouiller
     * seule via {@link IpUtils#getClientIp()}. Cette méthode reste utile si
     * le filtre souhaite forcer une valeur normalisée en amont (ex. après
     * avoir résolu une IP custom).</p>
     */
    public static void setCurrentIp(String ip) {
        currentIpHolder.set(ip);
    }

    /**
     * Nettoie le ThreadLocal (à appeler après la requête).
     */
    public static void clearCurrentIp() {
        currentIpHolder.remove();
    }
}
