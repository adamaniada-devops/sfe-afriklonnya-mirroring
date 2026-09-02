package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.repositories.ProfileRepository;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserInitializer {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public void run(String... args) {
        initializeSuperAdmins();
    }

    private void initializeSuperAdmins() {
        // 1. On récupère le profil SUPER_ADMIN par son nom, peu importe à quel Taxpayer il est lié
        Profile superAdminProfile = profileRepository.findByName("SUPER_ADMIN")
                .orElse(null);

        if (superAdminProfile == null) {
            log.error("Échec : Le profil SUPER_ADMIN est introuvable en base de données.");
            return;
        }

        // 2. Définition des administrateurs
        List<AdminConfig> admins = List.of(
                new AdminConfig("admin_afriklonnya_sfe", "admin_afriklonnya_sfe@sfe.bf", "+22600000000",
                        "yiMwzYgmvvJmTGgy441aGhiHV7x0Bp", "Super", "Admin"),
                new AdminConfig("super_admin_sfe_secondary", "secondary.sfe.admin@sfe.bf", "+22611111111",
                        "lkqXSYEcjMsMnAnCAHcHT6QjTwTVDf", "Secondary", "Admin")
        );

        // 3. Création des utilisateurs
        for (AdminConfig admin : admins) {
            createSuperAdminIfNotExists(admin, superAdminProfile);
        }
    }

    private void createSuperAdminIfNotExists(AdminConfig adminConfig, Profile superAdminProfile) {
        log.info("Vérification de l'utilisateur Super Admin '{}'...", adminConfig.username());

        if (!userRepository.existsByUsername(adminConfig.username())) {
            User superAdmin = User.builder()
                    .firstName(adminConfig.firstName())
                    .lastName(adminConfig.lastName())
                    .username(adminConfig.username())
                    .email(adminConfig.email())
                    .phone(adminConfig.phone())
                    .password(passwordEncoder.encode(adminConfig.rawPassword()))
                    .profile(superAdminProfile) // Le profil contient déjà le bon Taxpayer dedans !
                    .active(true)
                    .build();

            userRepository.save(superAdmin);
            log.info("Utilisateur Super Admin '{}' créé avec succès.", adminConfig.username());
        } else {
            log.debug("L'utilisateur Super Admin '{}' existe déjà.", adminConfig.username());
        }
    }

    private record AdminConfig(String username, String email, String phone, String rawPassword, String firstName, String lastName) {}
}
