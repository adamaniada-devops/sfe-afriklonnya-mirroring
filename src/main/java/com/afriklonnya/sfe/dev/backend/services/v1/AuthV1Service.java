package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.AuthDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.Permission;
import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.repositories.ProfileRepository;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;
import com.afriklonnya.sfe.dev.backend.repositories.LicenseRepository;
import com.afriklonnya.sfe.dev.backend.configs.securities.CustomUserDetailsService.UserPrincipal;
import com.afriklonnya.sfe.dev.backend.configs.securities.JwtUtil;

import jakarta.persistence.EntityNotFoundException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthV1Service {

        private final UserRepository userRepository;
        private final ProfileRepository profileRepository;
        private final PasswordEncoder passwordEncoder;
        private final AuthenticationManager authenticationManager;
        private final JwtUtil jwtUtil;
        private final LicenseRepository licenseRepository;

        // =====================================================================
        // LOGIN
        // =====================================================================
        @Transactional
        public AuthResponse login(LoginRequest request) {
                // Pas de try/catch : Spring Security lève déjà BadCredentialsException,
                // DisabledException, LockedException, CredentialsExpiredException…
                // Ces exceptions sont interceptées par GlobalExceptionHandler
                // (handleBadCredentials → 401, handleDisabled → 403, etc.)
                Authentication authentication = authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                request.getIdentifier(), request.getPassword())
                );

                UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();

                User user = userRepository.findById(principal.getId())
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Utilisateur introuvable avec l'id : " + principal.getId()));

                ensureUserHasValidLicense(user);

                String token = jwtUtil.generateToken(principal);

                return buildAuthResponse(user, token);
        }

        // =====================================================================
        // REFRESH TOKEN
        // =====================================================================
        @Transactional
        public AuthResponse refreshToken(RefreshTokenRequest request) {
                String oldToken = request.getRefreshToken();

                if (oldToken == null || oldToken.isBlank()) {
                throw new BadCredentialsException("Token de rafraîchissement manquant");
                }

                if (jwtUtil.isTokenRevoked(oldToken)) {
                throw new BadCredentialsException("Token révoqué, veuillez vous reconnecter");
                }

                String username = jwtUtil.extractUsername(oldToken);
                if (username == null) {
                throw new BadCredentialsException("Token invalide");
                }

                User user = userRepository.findByIdentifier(username)
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Utilisateur introuvable : " + username));

                if (Boolean.FALSE.equals(user.getActive())) {
                throw new DisabledException("Compte désactivé");
                }

                ensureUserHasValidLicense(user);

                UserPrincipal principal = buildUserPrincipal(user);
                String newToken = jwtUtil.generateToken(principal);

                jwtUtil.revokeToken(oldToken);

                return buildAuthResponse(user, newToken);
        }

        // =====================================================================
        // LOGOUT
        // =====================================================================
        @Transactional
        public void logout(String authHeader) {
                if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7);
                jwtUtil.revokeToken(token);
                log.debug("Token révoqué avec succès");
                }
        }

        // =====================================================================
        // GET CURRENT USER
        // =====================================================================
        @Transactional(readOnly = true)
        public UserInfoResponse getCurrentUser(UUID userId) {
                User user = userRepository.findById(userId)
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Utilisateur introuvable avec l'id : " + userId));

                return UserInfoResponse.builder()
                        .id(user.getId())
                        .username(user.getUsername())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .active(user.getActive())
                        .profileName(user.getProfile() != null ? user.getProfile().getName() : null)
                        .permissions(extractPermissionNames(user.getProfile()))
                        .build();
        }

        // =====================================================================
        // Helpers
        // =====================================================================

        /**
         * Vérifie qu'un utilisateur rattaché à un contribuable possède une licence valide.
         * Un utilisateur sans profil / sans taxpayer (utilisateur "global") passe le contrôle.
         *
         * Le message contient volontairement "licence" → il est intercepté par
         * {@code GlobalExceptionHandler.classifyLicenseError} qui renvoie 403 FORBIDDEN
         * (voir branche « aucune licence active »).
         */
        private void ensureUserHasValidLicense(User user) {
                Profile profile = user.getProfile();
                if (profile == null || profile.getTaxpayer() == null) {
                return; // utilisateur global → pas de vérification
                }

                Taxpayer taxpayer = profile.getTaxpayer();
                String ifu = taxpayer.getIfu();
                UUID taxpayerId = taxpayer.getId();
                String taxpayerName = taxpayer.getTradeName();
                LocalDate today = LocalDate.now();

                boolean hasValidLicense = !licenseRepository
                        .findValidLicensesByTaxpayerIfu(ifu, today)
                        .isEmpty();

                if (!hasValidLicense) {
                // ⚠ Le mot "licence" doit rester dans le message pour être classifié en 403.
                throw new IllegalStateException(
                        "Aucune licence active n'a été trouvée pour votre organisation "
                                + taxpayerName + " (taxpayerName: " + taxpayerName + ")."
                                + ifu + " (IFU: " + ifu + ")."
                                + " (taxpayerId: " + taxpayerId + ")"
                );
                }
        }

        private AuthResponse buildAuthResponse(User user, String token) {
                Profile profile = user.getProfile();
                return AuthResponse.builder()
                        .token(token)
                        .userId(user.getId())
                        .username(user.getUsername())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .profileId(profile != null ? profile.getId() : null)
                        .profileName(profile != null ? profile.getName() : null)
                        .permissions(extractPermissionNames(profile))
                        .build();
        }

        /**
         * Extrait les noms des permissions depuis le profil.
         * Renvoie un Set vide si aucun profil / aucune permission.
         */
        private Set<String> extractPermissionNames(Profile profile) {
                if (profile == null
                        || profile.getPermissions() == null
                        || profile.getPermissions().isEmpty()) {
                return Collections.emptySet();
                }
                return profile.getPermissions().stream()
                        .map(Permission::getName)
                        .filter(name -> name != null && !name.isBlank())
                        .collect(Collectors.toSet());
        }

        private UserPrincipal buildUserPrincipal(User user) {
                Set<SimpleGrantedAuthority> authorities = Collections.emptySet();
                Profile profile = user.getProfile();
                if (profile != null && profile.getPermissions() != null) {
                authorities = profile.getPermissions().stream()
                        .map(permission -> new SimpleGrantedAuthority(permission.getName()))
                        .collect(Collectors.toSet());
                }

                return new UserPrincipal(
                        user.getUsername(),
                        user.getPassword(),
                        true, true, true, true,
                        authorities,
                        user.getId(),
                        user.getEmail(),
                        user.getPhone()
                );
        }
}
