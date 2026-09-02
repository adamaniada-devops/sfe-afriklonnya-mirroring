package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.auth.*;
import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.repositories.ProfileRepository;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;
import com.afriklonnya.sfe.dev.backend.repositories.LicenseRepository;
import com.afriklonnya.sfe.dev.backend.configs.securities.CustomUserDetailsService.UserPrincipal;
import com.afriklonnya.sfe.dev.backend.configs.securities.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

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

        /**
         * Authentification d'un utilisateur par username/email/phone et mot de passe.
         * Vérifie également que le contribuable associé possède une licence valide.
         */
        @Transactional
        public AuthResponse login(LoginRequest request) {
                // Authentification via Spring Security
                Authentication authentication;
                try {
                authentication = authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(request.getIdentifier(), request.getPassword())
                );
                } catch (BadCredentialsException e) {
                throw new RuntimeException("Identifiant ou mot de passe incorrect");
                } catch (DisabledException e) {
                throw new RuntimeException("Compte désactivé, veuillez contacter l'administrateur");
                }

                // Récupération du UserPrincipal
                UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
                User user = userRepository.findById(principal.getId())
                        .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

                // Vérification de la licence avant génération du token
                ensureUserHasValidLicense(user);

                // Génération du token JWT
                String token = jwtUtil.generateToken(principal);

                // Construction de la réponse
                return AuthResponse.builder()
                        .token(token)
                        .userId(user.getId())
                        .username(user.getUsername())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .profileId(user.getProfile() != null ? user.getProfile().getId() : null)
                        .build();
        }

        /**
         * Vérifie que l'utilisateur a une licence valide si son profil est lié à un taxpayer.
         * Si le profil ou le taxpayer est absent, la vérification est ignorée.
         * Lève une RuntimeException si aucune licence valide n'est trouvée.
         */
        private void ensureUserHasValidLicense(User user) {
                Profile profile = user.getProfile();
                if (profile == null || profile.getTaxpayer() == null) {
                        // Pas de taxpayer associé → pas de restriction de licence
                        return;
                }

                UUID taxpayerId = profile.getTaxpayer().getId();
                LocalDate today = LocalDate.now();

                boolean hasValidLicense = !licenseRepository
                        .findValidLicensesByTaxpayerId(taxpayerId, today)
                        .isEmpty();

                if (!hasValidLicense) {
                throw new RuntimeException(
                        "Votre licence a expiré ou a été révoquée. Veuillez contacter l'administrateur."
                );
                }
        }

        /**
         * Inscription d'un nouvel utilisateur.
         * Au moins un identifiant (username, email, phone) doit être fourni.
         * Le mot de passe est encodé avant sauvegarde.
         * Un profil par défaut est attribué.
         */
        @Transactional
        public AuthResponse register(RegisterRequest request) {
                // Vérifier si l'utilisateur existe déjà (au moins un identifiant)
                if (userRepository.existsByUsernameOrEmailOrPhone(
                        request.getUsername(), request.getEmail(), request.getPhone())) {
                throw new RuntimeException("Un utilisateur avec ce nom d'utilisateur, email ou téléphone existe déjà");
                }

                // Récupérer le profil par défaut (à créer au préalable en base)
                Profile defaultProfile = profileRepository.findByName("ROLE_USER")
                        .orElseThrow(() -> new RuntimeException("Profil par défaut non configuré"));

                // Création du nouvel utilisateur
                User newUser = User.builder()
                        .username(request.getUsername())
                        .email(request.getEmail())
                        .phone(request.getPhone())
                        .password(passwordEncoder.encode(request.getPassword()))
                        .profile(defaultProfile)
                        .active(true)      // Compte actif par défaut
                        .build();

                User savedUser = userRepository.save(newUser);

                // Générer le token JWT
                UserPrincipal principal = new UserPrincipal(
                        savedUser.getUsername(),
                        savedUser.getPassword(),
                        true, true, true, true,
                        savedUser.getProfile().getPermissions().stream()
                                .map(p -> new org.springframework.security.core.authority.SimpleGrantedAuthority(p.getName()))
                                .collect(java.util.stream.Collectors.toSet()),
                        savedUser.getId(),
                        savedUser.getEmail(),
                        savedUser.getPhone()
                );
                String token = jwtUtil.generateToken(principal);

                return AuthResponse.builder()
                        .token(token)
                        .userId(savedUser.getId())
                        .username(savedUser.getUsername())
                        .email(savedUser.getEmail())
                        .phone(savedUser.getPhone())
                        .profileId(savedUser.getProfile().getId())
                        .build();
        }

        /**
         * Déconnexion : révoque le token courant.
         */
        @Transactional
        public void logout(String authHeader) {
                if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7);
                jwtUtil.revokeToken(token);
                log.debug("Token révoqué avec succès");
                }
        }

        /**
         * Rafraîchissement du token JWT.
         * On suppose que le token actuel est encore valide mais proche d'expiration.
         * On génère un nouveau token pour le même utilisateur.
         */
        @Transactional
        public AuthResponse refreshToken(RefreshTokenRequest request) {
                String oldToken = request.getRefreshToken();
                if (jwtUtil.isTokenRevoked(oldToken)) {
                throw new RuntimeException("Token révoqué, veuillez vous reconnecter");
                }

                String username = jwtUtil.extractUsername(oldToken);
                if (username == null) {
                throw new RuntimeException("Token invalide");
                }

                // Recharger l'utilisateur
                User user = userRepository.findByIdentifier(username)
                        .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

                if (Boolean.FALSE.equals(user.getActive())) {
                throw new RuntimeException("Compte désactivé");
                }

                // Vérifier également la licence lors du refresh (optionnel mais recommandé)
                ensureUserHasValidLicense(user);

                // Générer un nouveau token
                UserPrincipal principal = new UserPrincipal(
                        user.getUsername(),
                        user.getPassword(),
                        true, true, true, true,
                        user.getProfile().getPermissions().stream()
                                .map(p -> new org.springframework.security.core.authority.SimpleGrantedAuthority(p.getName()))
                                .collect(java.util.stream.Collectors.toSet()),
                        user.getId(),
                        user.getEmail(),
                        user.getPhone()
                );
                String newToken = jwtUtil.generateToken(principal);

                // Révoquer l'ancien token (optionnel, mais recommandé)
                jwtUtil.revokeToken(oldToken);

                return AuthResponse.builder()
                        .token(newToken)
                        .userId(user.getId())
                        .username(user.getUsername())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .profileId(user.getProfile() != null ? user.getProfile().getId() : null)
                        .build();
        }

        /**
         * Récupère les informations de l'utilisateur authentifié.
         */
        @Transactional(readOnly = true)
        public UserInfoResponse getCurrentUser(UUID userId) {
                User user = userRepository.findById(userId)
                        .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

                return UserInfoResponse.builder()
                        .id(user.getId())
                        .username(user.getUsername())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .active(user.getActive())
                        .profileName(user.getProfile() != null ? user.getProfile().getName() : null)
                        .permissions(user.getProfile() != null && user.getProfile().getPermissions() != null ?
                                user.getProfile().getPermissions().stream().map(p -> p.getName()).collect(java.util.stream.Collectors.toSet()) :
                                java.util.Collections.emptySet())
                        .build();
        }
}
