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
 * Utilitaire pour récupérer les informations de l'utilisateur authentifié
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserUtils {

    private final UserRepository userRepository;

    /**
     * ThreadLocal pour stocker l'adresse IP de la requête courante
     */
    private static final ThreadLocal<String> currentIpHolder = new ThreadLocal<>();

    /**
     * Récupère l'ID de l'utilisateur courant
     */
    public static UUID getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal) {
            return ((UserPrincipal) auth.getPrincipal()).getId();
        }
        return null;
    }

    /**
     * Récupère l'utilisateur courant complet
     */
    public User getCurrentUser() {
        UUID userId = getCurrentUserId();
        if (userId == null) {
            return null;
        }
        return userRepository.findById(userId).orElse(null);
    }

    /**
     * Récupère le nom d'utilisateur (username) de l'utilisateur courant
     */
    public String getCurrentUserUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null) {
            return auth.getName();
        }
        return null;
    }

    /**
     * Récupère le nom complet (Prénom NOM) de l'utilisateur courant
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
     * Récupère le prénom de l'utilisateur courant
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
     * Récupère le nom de l'utilisateur courant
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
     * ⚠ CORRECTION : on ne charge plus User → Profile → Taxpayer via des
     * proxies LAZY. On exécute une requête scalaire qui ramène directement
     * l'UUID du taxpayer. Aucun proxy Hibernate n'est créé, donc aucune
     * LazyInitializationException possible même hors transaction.
     *
     * @return l'UUID du taxpayer, ou null si l'utilisateur n'en a pas.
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
     */
    public String getCurrentUserIp() {
        return currentIpHolder.get();
    }

    /**
     * Définit l'adresse IP de la requête courante (à appeler dans un filtre).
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
