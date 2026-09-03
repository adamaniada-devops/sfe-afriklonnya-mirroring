package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.*;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class TaxpayerOnboardingInitializer implements CommandLineRunner {

    private final TaxpayerRepository taxpayerRepository;
    private final ProfileRepository profileRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    private static final String DEFAULT_IFU = "00012345A";
    private static final String SUPER_ADMIN_PREFIX = "SUPER_ADMIN_";

    // Permissions à conserver pour les modules concernés
    private static final String LICENSE_VIEW_PERMISSION = "SFE_LICENSE_VIEW";
    private static final String TAXPAYER_VIEW_PERMISSION = "SFE_TAXPAYER_VIEW";
    private static final String LICENSE_PREFIX = "SFE_LICENSE_";
    private static final String TAXPAYER_PREFIX = "SFE_TAXPAYER_";

    private static final List<AdminConfig> DEFAULT_ADMINS = List.of(
            new AdminConfig("admin_afriklonnya_sfe", "admin_afriklonnya_sfe@sfe.bf", "+22600000000",
                    "yiMwzYgmvvJmTGgy441aGhiHV7x0Bp", "Super", "Admin"),
            new AdminConfig("super_admin_sfe_secondary", "secondary.sfe.admin@sfe.bf", "+22611111111",
                    "lkqXSYEcjMsMnAnCAHcHT6QjTwTVDf", "Secondary", "Admin")
    );

    @Override
    @Transactional
    public void run(String... args) {
        log.info("=== Initialisation complète : Taxpayer + Profil SUPER_ADMIN + Utilisateurs ===");

        Taxpayer taxpayer = initializeTaxpayer();
        if (taxpayer == null) {
            log.error("Arrêt de l'initialisation : contribuable introuvable ou non créé.");
            return;
        }

        Profile superAdminProfile = initializeSuperAdminProfile(taxpayer);
        if (superAdminProfile == null) {
            log.error("Arrêt de l'initialisation : profil SUPER_ADMIN introuvable ou non créé.");
            return;
        }

        initializeSuperAdminUsers(superAdminProfile);

        log.info("=== Initialisation complète terminée avec succès ===");
    }

    private Taxpayer initializeTaxpayer() {
        log.info("1. Vérification du contribuable par défaut (IFU: {})...", DEFAULT_IFU);

        if (taxpayerRepository.existsByIfu(DEFAULT_IFU)) {
            log.debug("Le contribuable avec IFU {} existe déjà.", DEFAULT_IFU);
            return taxpayerRepository.findByIfu(DEFAULT_IFU).orElse(null);
        }

        Taxpayer taxpayer = Taxpayer.builder()
                .tradeName("Afrik Lonnya SA")
                .ifu(DEFAULT_IFU)
                .rccm("BF OUA 2024 B 1234")
                .address("Ouagadougou, Quartier Ouaga 2000")
                .phone("+226 25 30 00 00")
                .email("contact@afriklonnya.bf")
                .taxOffice("Direction des Grandes Entreprises (DGE)")
                .taxRegime("Réel Normal d'Imposition (RNI)")
                .logoUrl("https://exemple.com/logo.png")
                .active(true)
                .bankAccounts(new ArrayList<>())
                .build();

        taxpayer.getBankAccounts().add(
                BankAccount.builder()
                        .accountNumber("BF123456789")
                        .bankName("Bank Of Africa - Burkina Faso")
                        .currency("XOF")
                        .taxpayer(taxpayer)
                        .active(true)
                        .build()
        );
        taxpayer.getBankAccounts().add(
                BankAccount.builder()
                        .accountNumber("BF987654321")
                        .bankName("Ecobank Burkina")
                        .currency("EUR")
                        .taxpayer(taxpayer)
                        .active(true)
                        .build()
        );

        taxpayer = taxpayerRepository.save(taxpayer);
        log.info("Contribuable '{}' créé avec {} compte(s) bancaire(s).",
                taxpayer.getTradeName(), taxpayer.getBankAccounts().size());
        return taxpayer;
    }

    private Profile initializeSuperAdminProfile(Taxpayer taxpayer) {
        String profileName = buildSuperAdminProfileName(taxpayer.getTradeName());
        log.info("2. Vérification du profil {} pour le contribuable {}...",
                profileName, taxpayer.getTradeName());

        if (profileRepository.existsByNameAndTaxpayer(profileName, taxpayer)) {
            Profile existingProfile = profileRepository.findByNameAndTaxpayer(profileName, taxpayer)
                    .orElse(null);
            if (existingProfile != null) {
                syncPermissions(existingProfile);
                log.debug("Profil {} existant, permissions synchronisées.", profileName);
                return existingProfile;
            }
        }

        List<Permission> filteredPermissions = getSuperAdminPermissions();

        Profile superAdminProfile = Profile.builder()
                .name(profileName)
                .description("Administrateur Suprême (Accès total au système pour ce contribuable, hors gestion des licences et contribuables)")
                .taxpayer(taxpayer)
                .permissions(new HashSet<>(filteredPermissions))
                .active(true)
                .build();

        superAdminProfile = profileRepository.save(superAdminProfile);
        log.info("Profil {} créé avec {} permissions (filtrées) pour le contribuable {}.",
                profileName, filteredPermissions.size(), taxpayer.getTradeName());
        return superAdminProfile;
    }

    private void syncPermissions(Profile profile) {
        List<Permission> filteredPermissions = getSuperAdminPermissions();
        Set<Permission> currentPermissions = profile.getPermissions();
        Set<Permission> expectedPermissions = new HashSet<>(filteredPermissions);

        if (!currentPermissions.equals(expectedPermissions)) {
            profile.setPermissions(expectedPermissions);
            profileRepository.save(profile);
            log.info("Permissions du profil {} synchronisées ({} permissions).",
                    profile.getName(), expectedPermissions.size());
        }
    }

    /**
     * Retourne la liste des permissions pour le Super Admin en excluant :
     * - toutes les permissions du module licence sauf SFE_LICENSE_VIEW
     * - toutes les permissions du module contribuable sauf SFE_TAXPAYER_VIEW
     */
    private List<Permission> getSuperAdminPermissions() {
        List<Permission> allPermissions = permissionRepository.findAll();
        return allPermissions.stream()
                .filter(permission -> {
                    String name = permission.getName();
                    if (name.startsWith(LICENSE_PREFIX)) {
                        return name.equals(LICENSE_VIEW_PERMISSION);
                    }
                    if (name.startsWith(TAXPAYER_PREFIX)) {
                        return name.equals(TAXPAYER_VIEW_PERMISSION);
                    }
                    return true; // conserver toutes les autres
                })
                .collect(Collectors.toList());
    }

    private void initializeSuperAdminUsers(Profile superAdminProfile) {
        log.info("3. Création des utilisateurs Super Admin...");

        for (AdminConfig admin : DEFAULT_ADMINS) {
            if (!userRepository.existsByUsername(admin.username())) {
                User user = User.builder()
                        .firstName(admin.firstName())
                        .lastName(admin.lastName())
                        .username(admin.username())
                        .email(admin.email())
                        .phone(admin.phone())
                        .password(passwordEncoder.encode(admin.rawPassword()))
                        .profile(superAdminProfile)
                        .active(true)
                        .build();

                userRepository.save(user);
                log.info("Utilisateur Super Admin '{}' créé avec succès.", admin.username());
            } else {
                log.debug("L'utilisateur Super Admin '{}' existe déjà.", admin.username());
            }
        }
    }

    private String buildSuperAdminProfileName(String tradeName) {
        if (tradeName == null || tradeName.isBlank()) {
            return SUPER_ADMIN_PREFIX + "DEFAULT";
        }

        String normalized = Normalizer.normalize(tradeName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        normalized = normalized.toUpperCase()
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_+|_+$", "");

        String profileName = SUPER_ADMIN_PREFIX + normalized;
        return profileName.length() > 100 ? profileName.substring(0, 100) : profileName;
    }

    private record AdminConfig(String username, String email, String phone, String rawPassword, String firstName, String lastName) {
        //
    }
}
