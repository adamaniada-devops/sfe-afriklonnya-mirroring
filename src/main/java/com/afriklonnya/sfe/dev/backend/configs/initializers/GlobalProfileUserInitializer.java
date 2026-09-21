package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.Permission;
import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.repositories.PermissionRepository;
import com.afriklonnya.sfe.dev.backend.repositories.ProfileRepository;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;

/**
 * Initialise le profil global {@code SUPER_ADMIN_GLOBAL} (sans contribuable)
 * ainsi que ses utilisateurs administrateurs globaux.
 *
 * <p><b>Important :</b> cette classe n'implémente <b>pas</b> {@link org.springframework.boot.CommandLineRunner}.
 * Elle est invoquée <b>une seule fois</b> par {@link CustomDataInitializer} pour garantir
 * un ordre d'initialisation maîtrisé et éviter une double exécution par Spring Boot.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GlobalProfileUserInitializer {

    private final ProfileRepository profileRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    private static final String GLOBAL_SUPER_ADMIN_PROFILE_NAME = "SUPER_ADMIN_GLOBAL";

    // Liste des utilisateurs globaux à créer (extensible)
    private static final List<AdminConfig> GLOBAL_ADMINS = List.of(
            new AdminConfig(
                    "global_admin",
                    "global.admin@sfe.bf",
                    "+22600000001",
                    "ZZMXiWWuLxnsB1Jyrz0jLG2e10Dx84AJFCXWjVWriRPsByEZIU",
                    "Global",
                    "Administrator"
            )
            // new AdminConfig("global_admin_2", "global.admin2@sfe.bf", "+22600000002",
            //         "0fR3oKDIoLgsnBY2hyLXcCAj7Gm1n2q7KkE6k2n3K1zkflzpKO", "Second", "Global Admin")
    );

    /**
     * Point d'entrée appelé par {@link CustomDataInitializer}.
     * La signature reste compatible avec un appel type {@code run(args)}.
     */
    @Transactional
    public void run(String... args) {
        log.info("=== Initialisation du profil global SUPER_ADMIN_GLOBAL et de ses utilisateurs ===");

        // 1. Créer ou synchroniser le profil global
        Profile globalProfile = initializeGlobalSuperAdminProfile();
        if (globalProfile == null) {
            log.error("Arrêt de l'initialisation : profil global SUPER_ADMIN_GLOBAL introuvable ou non créé.");
            return;
        }

        // 2. Créer les utilisateurs globaux
        initializeGlobalAdminUsers(globalProfile);

        log.info("=== Initialisation globale terminée avec succès ===");
    }

    /**
     * Étape 1 : Création du profil global SUPER_ADMIN_GLOBAL (sans contribuable)
     * avec toutes les permissions, s'il n'existe pas déjà.
     */
    private Profile initializeGlobalSuperAdminProfile() {
        log.info("1. Vérification du profil global {}...", GLOBAL_SUPER_ADMIN_PROFILE_NAME);

        if (profileRepository.existsByNameAndTaxpayerIsNull(GLOBAL_SUPER_ADMIN_PROFILE_NAME)) {
            Profile existingProfile = profileRepository.findByNameAndTaxpayerIsNull(GLOBAL_SUPER_ADMIN_PROFILE_NAME)
                    .orElse(null);
            if (existingProfile != null) {
                syncPermissions(existingProfile);
                log.debug("Profil global {} existant, permissions synchronisées.", GLOBAL_SUPER_ADMIN_PROFILE_NAME);
                return existingProfile;
            }
        }

        List<Permission> allPermissions = permissionRepository.findAll();

        Profile globalProfile = Profile.builder()
                .name(GLOBAL_SUPER_ADMIN_PROFILE_NAME)
                .description("Administrateur global du système (tous les contribuables)")
                .taxpayer(null) // Pas de contribuable associé
                .permissions(new HashSet<>(allPermissions))
                .active(true)
                .build();

        globalProfile = profileRepository.save(globalProfile);
        log.info("Profil global {} créé avec {} permissions.", GLOBAL_SUPER_ADMIN_PROFILE_NAME, allPermissions.size());
        return globalProfile;
    }

    /**
     * Synchronise les permissions d'un profil existant avec toutes les permissions actuelles.
     */
    private void syncPermissions(Profile profile) {
        List<Permission> allPermissions = permissionRepository.findAll();
        if (profile.getPermissions().size() != allPermissions.size()) {
            profile.setPermissions(new HashSet<>(allPermissions));
            profileRepository.save(profile);
            log.info("Permissions du profil {} synchronisées ({} permissions).",
                    profile.getName(), allPermissions.size());
        }
    }

    /**
     * Étape 2 : Création des utilisateurs super admin globaux, liés au profil global.
     */
    private void initializeGlobalAdminUsers(Profile globalProfile) {
        log.info("2. Création des utilisateurs globaux...");

        for (AdminConfig admin : GLOBAL_ADMINS) {
            if (!userRepository.existsByUsername(admin.username())) {
                User globalAdmin = User.builder()
                        .firstName(admin.firstName())
                        .lastName(admin.lastName())
                        .username(admin.username())
                        .email(admin.email())
                        .phone(admin.phone())
                        .password(passwordEncoder.encode(admin.rawPassword()))
                        .profile(globalProfile)
                        .active(true)
                        .build();

                userRepository.save(globalAdmin);
                log.info("Utilisateur global '{}' créé avec succès.", admin.username());
            } else {
                log.debug("L'utilisateur global '{}' existe déjà.", admin.username());
            }
        }
    }

    /**
     * Structure de configuration d'un administrateur global.
     */
    private record AdminConfig(String username, String email, String phone, String rawPassword,
                               String firstName, String lastName) {
    }
}
