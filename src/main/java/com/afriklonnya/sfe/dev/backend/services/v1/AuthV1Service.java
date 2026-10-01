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
import java.util.Date;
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
        // CHECK AUTH — nouvelle méthode
        // =====================================================================
        /**
         * Vérifie l'état d'authentification à partir du token brut (avec ou sans préfixe "Bearer ").
         * Renvoie authenticated=false + reason si le token est invalide, révoqué, expiré,
         * si l'utilisateur est introuvable ou désactivé.
         */
        @Transactional(readOnly = true)
        public AuthCheckResponse checkAuth(String bearerToken) {
                if (bearerToken == null || bearerToken.isBlank()) {
                return AuthCheckResponse.builder()
                        .authenticated(false)
                        .reason("Token manquant")
                        .build();
                }

                String token = bearerToken.startsWith("Bearer ")
                        ? bearerToken.substring(7)
                        : bearerToken;

                // 1. Token révoqué ?
                try {
                if (jwtUtil.isTokenRevoked(token)) {
                        return AuthCheckResponse.builder()
                                .authenticated(false)
                                .reason("Token révoqué")
                                .build();
                }
                } catch (Exception e) {
                return AuthCheckResponse.builder()
                        .authenticated(false)
                        .reason("Token invalide")
                        .build();
                }

                // 2. Extraction des claims
                String username;
                Date expiration;
                try {
                username = jwtUtil.extractUsername(token);
                expiration = jwtUtil.extractExpiration(token);
                } catch (Exception e) {
                return AuthCheckResponse.builder()
                        .authenticated(false)
                        .reason("Token illisible ou expiré")
                        .build();
                }

                if (username == null) {
                return AuthCheckResponse.builder()
                        .authenticated(false)
                        .reason("Token invalide")
                        .build();
                }

                // 3. Expiration explicite (au cas où)
                if (expiration != null && expiration.before(new Date())) {
                return AuthCheckResponse.builder()
                        .authenticated(false)
                        .reason("Token expiré")
                        .build();
                }

                // 4. Utilisateur
                User user = userRepository.findByIdentifier(username).orElse(null);
                if (user == null) {
                return AuthCheckResponse.builder()
                        .authenticated(false)
                        .reason("Utilisateur introuvable")
                        .build();
                }

                if (Boolean.FALSE.equals(user.getActive())) {
                return AuthCheckResponse.builder()
                        .authenticated(false)
                        .reason("Compte désactivé")
                        .build();
                }

                long expiresIn = expiration != null
                        ? Math.max(0L, (expiration.getTime() - System.currentTimeMillis()) / 1000)
                        : 0L;

                Profile profile = user.getProfile();

                return AuthCheckResponse.builder()
                        .authenticated(true)
                        .userId(user.getId())
                        .username(user.getUsername())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .profileId(profile != null ? profile.getId() : null)
                        .profileName(profile != null ? profile.getName() : null)
                        .permissions(extractPermissionNames(profile))
                        .expiresIn(expiresIn)
                        .build();
        }

        // =====================================================================
        // Helpers
        // =====================================================================

        private void ensureUserHasValidLicense(User user) {
                Profile profile = user.getProfile();
                if (profile == null || profile.getTaxpayer() == null) {
                return; // utilisateur global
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
