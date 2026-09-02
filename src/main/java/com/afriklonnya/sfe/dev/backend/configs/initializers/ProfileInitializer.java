package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.Permission;
import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.PermissionRepository;
import com.afriklonnya.sfe.dev.backend.repositories.ProfileRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class ProfileInitializer {

    private final ProfileRepository profileRepository;
    private final PermissionRepository permissionRepository;
    private final TaxpayerRepository taxpayerRepository;

    @Transactional
    public void run(String... args) {
        initializeSuperAdminWithTaxpayer();
    }

    private void initializeSuperAdminWithTaxpayer() {
        log.info("Vérification du profil SUPER_ADMIN lié au contribuable par défaut...");

        // 1. Récupérer le contribuable par défaut (Afrik Lonnya SA) via son IFU
        String defaultIfu = "00012345A";
        Optional<Taxpayer> taxpayerOpt = taxpayerRepository.findByIfu(defaultIfu);

        if (taxpayerOpt.isEmpty()) {
            log.error("Impossible de créer le SUPER_ADMIN : Le contribuable avec l'IFU {} n'existe pas en base.", defaultIfu);
            return;
        }

        Taxpayer taxpayer = taxpayerOpt.get();
        String superAdminName = "SUPER_ADMIN";

        // 2. Vérifier si ce profil existe DÉJÀ pour ce contribuable précis
        if (!profileRepository.existsByNameAndTaxpayer(superAdminName, taxpayer)) {
            
            // Récupérer toutes les permissions
            List<Permission> allPermissions = permissionRepository.findAll();
            
            // Créer le profil Super Admin LIÉ au contribuable
            Profile superAdmin = Profile.builder()
                    .name(superAdminName)
                    .description("Administrateur Suprême (Accès total au système pour ce contribuable)")
                    .taxpayer(taxpayer) // ← ICI : Le Super Admin est maintenant lié à Afrik Lonnya SA
                    .permissions(new HashSet<>(allPermissions))
                    .build();

            profileRepository.save(superAdmin);
            log.info("Profil {} créé avec succès pour le contribuable {} ({} permissions).", 
                    superAdminName, taxpayer.getTradeName(), allPermissions.size());
        } else {
            // Optionnel : Synchroniser les permissions si le profil existe déjà pour ce contribuable
            syncSuperAdminPermissions(superAdminName, taxpayer);
        }
    }

    private void syncSuperAdminPermissions(String name, Taxpayer taxpayer) {
        profileRepository.findByNameAndTaxpayer(name, taxpayer)
                .ifPresent(profile -> {
                    List<Permission> allPermissions = permissionRepository.findAll();
                    if (profile.getPermissions().size() != allPermissions.size()) {
                        profile.setPermissions(new HashSet<>(allPermissions));
                        profileRepository.save(profile);
                        log.info("Permissions du profil {} pour {} synchronisées.", name, taxpayer.getTradeName());
                    }
                });
    }
}
