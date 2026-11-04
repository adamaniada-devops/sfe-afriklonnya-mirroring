package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.Permission;
import com.afriklonnya.sfe.dev.backend.repositories.PermissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class PermissionInitializer {

    private final PermissionRepository permissionRepository;

    // Cette méthode est appelée manuellement par CustomDataInitializer
    public void run(String... args) {
        initializePermissions();
    }

    private void initializePermissions() {
        log.info("Début de l'initialisation des permissions...");

        List<Permission> defaultPermissions = Arrays.asList(
            // --- ACCÈS SIDEBAR (Menus principaux) ---
            createPermission("SFE_MENU_DASHBOARD_VIEW", "Accès au menu Dashboard"),

            // --- GESTION DES PERMISSIONS ---
            createPermission("SFE_PERMISSION_VIEW", "Voir les permissions"),
            createPermission("SFE_PERMISSION_CREATE", "Créer une permission"),
            createPermission("SFE_PERMISSION_UPDATE", "Mettre à jour une permission"),
            createPermission("SFE_PERMISSION_DELETE", "Supprimer une permission"),
            createPermission("SFE_PERMISSION_BULK_DELETE", "Supprimer des permissions en masse"),

            // --- GESTION DES PROFILS ---
            createPermission("SFE_PROFILE_VIEW", "Voir les profils"),
            createPermission("SFE_PROFILE_CREATE", "Créer un profil"),
            createPermission("SFE_PROFILE_UPDATE", "Mettre à jour un profil"),
            createPermission("SFE_PROFILE_DELETE", "Supprimer un profil"),
            createPermission("SFE_PROFILE_BULK_DELETE", "Supprimer des profils en masse"),
            createPermission("SFE_PROFILE_ASSIGN_PERM", "Assigner des permissions"),

            // --- GESTION DES CONTRIBUABLES ---
            createPermission("SFE_TAXPAYER_VIEW", "Voir les contribuables"),
            createPermission("SFE_TAXPAYER_CREATE", "Créer un contribuable"),
            createPermission("SFE_TAXPAYER_UPDATE", "Mettre à jour un contribuable"),
            createPermission("SFE_TAXPAYER_DELETE", "Supprimer un contribuable"),
            createPermission("SFE_TAXPAYER_BULK_DELETE", "Supprimer des contribuables en masse"),

            // --- GESTION DES UTILISATEURS ---
            createPermission("SFE_USER_VIEW", "Voir les utilisateurs"),
            createPermission("SFE_USER_CREATE", "Créer un utilisateur"),
            createPermission("SFE_USER_UPDATE", "Mettre à jour un utilisateur"),
            createPermission("SFE_USER_DELETE", "Supprimer un utilisateur"),
            createPermission("SFE_USER_BULK_DELETE", "Supprimer des utilisateurs en masse"),

            // --- GESTION DES CLIENTS ---
            createPermission("SFE_CUSTOMER_VIEW", "Voir les clients"),
            createPermission("SFE_CUSTOMER_CREATE", "Créer un client"),
            createPermission("SFE_CUSTOMER_UPDATE", "Mettre à jour un client"),
            createPermission("SFE_CUSTOMER_DELETE", "Supprimer un client"),
            createPermission("SFE_CUSTOMER_BULK_DELETE", "Supprimer des clients en masse"),

            // --- GESTION DES POINTS DE VENTE ---
            createPermission("SFE_POINTOFSALE_VIEW", "Voir les points de vente"),
            createPermission("SFE_POINTOFSALE_CREATE", "Créer un point de vente"),
            createPermission("SFE_POINTOFSALE_UPDATE", "Mettre à jour un point de vente"),
            createPermission("SFE_POINTOFSALE_DELETE", "Supprimer un point de vente"),
            createPermission("SFE_POINTOFSALE_BULK_DELETE", "Supprimer des points de vente en masse"),

            // --- GESTION DES LIGNES DE COMMENTAIRE ---
            createPermission("SFE_COMMENT_LINE_VIEW", "Voir les lignes de commentaire"),
            createPermission("SFE_COMMENT_LINE_CREATE", "Créer une ligne de commentaire"),
            createPermission("SFE_COMMENT_LINE_UPDATE", "Mettre à jour une ligne de commentaire"),
            createPermission("SFE_COMMENT_LINE_DELETE", "Supprimer une ligne de commentaire"),
            createPermission("SFE_COMMENT_LINE_BULK_DELETE", "Supprimer des lignes de commentaire en masse"),

            // --- NUMÉRAIRE (spec §2.13) ---
            createPermission("SFE_CASH_MOVEMENT_VIEW", "Voir les dépôts et retraits de numéraire"),
            createPermission("SFE_CASH_MOVEMENT_CREATE", "Enregistrer un dépôt ou un retrait de numéraire"),

            // --- RAPPORT D'INVENTAIRE (spec §2.20) ---
            createPermission("SFE_INVENTORY_REPORT_VIEW", "Générer le rapport d'inventaire indépendant"),

            // --- TABLEAUX DE PARAMÉTRAGE (spec §2.35) ---
            createPermission("SFE_PARAMETER_TABLE_VIEW", "Voir les tableaux de paramétrage"),
            createPermission("SFE_PARAMETER_TABLE_UPDATE", "Mettre à jour les libellés et états des tableaux de paramétrage"),

            // --- GESTION DES GROUPES DE TVA ---
            createPermission("SFE_TAXGROUP_VIEW", "Voir les groupes de TVA"),
            createPermission("SFE_TAXGROUP_CREATE", "Créer un groupe de TVA"),
            createPermission("SFE_TAXGROUP_UPDATE", "Mettre à jour un groupe de TVA"),
            createPermission("SFE_TAXGROUP_DELETE", "Supprimer un groupe de TVA"),
            createPermission("SFE_TAXGROUP_BULK_DELETE", "Supprimer des groupes de TVA en masse"),

            // --- GESTION DES GROUPES DE PRÉLÈVEMENT À LA SOURCE ---
            createPermission("SFE_WITHHOLDING_TAX_GROUP_VIEW", "Voir les groupes de prélèvement à la source"),
            createPermission("SFE_WITHHOLDING_TAX_GROUP_CREATE", "Créer un groupe de prélèvement à la source"),
            createPermission("SFE_WITHHOLDING_TAX_GROUP_UPDATE", "Mettre à jour un groupe de prélèvement à la source"),
            createPermission("SFE_WITHHOLDING_TAX_GROUP_DELETE", "Supprimer un groupe de prélèvement à la source"),
            createPermission("SFE_WITHHOLDING_TAX_GROUP_BULK_DELETE", "Supprimer des groupes de prélèvement en masse"),

            // --- GESTION DES ARTICLES / SERVICES ---
            createPermission("SFE_ITEM_VIEW", "Voir les articles/services"),
            createPermission("SFE_ITEM_CREATE", "Créer un article/service"),
            createPermission("SFE_ITEM_UPDATE", "Mettre à jour un article/service"),
            createPermission("SFE_ITEM_DELETE", "Supprimer un article/service"),
            createPermission("SFE_ITEM_BULK_DELETE", "Supprimer des articles/services en masse"),

            // --- GESTION DES FACTURES ---
            createPermission("SFE_INVOICE_VIEW", "Voir les factures"),
            createPermission("SFE_INVOICE_CREATE", "Créer une facture"),
            createPermission("SFE_INVOICE_UPDATE", "Mettre à jour une facture"),
            createPermission("SFE_INVOICE_DELETE", "Supprimer une facture"),
            createPermission("SFE_INVOICE_BULK_DELETE", "Supprimer des factures en masse"),
            createPermission("SFE_INVOICE_CERTIFY", "Certifier une facture auprès du MCF"),
            createPermission("SFE_INVOICE_VALIDATE", "Valider ou rejeter une facture initialisée (checker)"),
            createPermission("SFE_INVOICE_MARK_DUPLICATE", "Marquer une facture comme duplicata"),

            // --- GESTION DES LIGNES DE FACTURE ---
            createPermission("SFE_INVOICE_LINE_VIEW", "Voir les lignes de facture"),
            createPermission("SFE_INVOICE_LINE_CREATE", "Créer une ligne de facture"),
            createPermission("SFE_INVOICE_LINE_UPDATE", "Mettre à jour une ligne de facture"),
            createPermission("SFE_INVOICE_LINE_DELETE", "Supprimer une ligne de facture"),
            createPermission("SFE_INVOICE_LINE_BULK_DELETE", "Supprimer des lignes de facture en masse"),

            // --- GESTION DES CONFIGURATIONS MCF ---
            createPermission("SFE_MCF_CONFIG_VIEW", "Voir les configurations MCF"),
            createPermission("SFE_MCF_CONFIG_CREATE", "Créer une configuration MCF"),
            createPermission("SFE_MCF_CONFIG_UPDATE", "Mettre à jour une configuration MCF"),
            createPermission("SFE_MCF_CONFIG_DELETE", "Supprimer une configuration MCF"),
            createPermission("SFE_MCF_CONFIG_BULK_DELETE", "Supprimer des configurations MCF en masse"),

            // --- GESTION DU JOURNAL ÉLECTRONIQUE ---
            createPermission("SFE_JOURNAL_VIEW", "Consulter le journal électronique"),
            createPermission("SFE_JOURNAL_ADMIN", "Écrire manuellement dans le journal (admin)"),

            // --- GESTION DES MOUVEMENTS DE STOCK ---
            createPermission("SFE_STOCK_MOVEMENT_VIEW", "Voir l'historique des mouvements de stock"),
            createPermission("SFE_STOCK_MOVEMENT_CREATE", "Créer un mouvement de stock manuel"),
            createPermission("SFE_STOCK_MOVEMENT_UPDATE", "Mettre à jour un mouvement de stock"),
            createPermission("SFE_STOCK_MOVEMENT_DELETE", "Supprimer un mouvement de stock"),
            createPermission("SFE_STOCK_MOVEMENT_BULK_DELETE", "Supprimer des mouvements de stock en masse"),

            // --- GESTION DES LICENCES (NOUVEAU) ---
            createPermission("SFE_LICENSE_VIEW", "Voir les licences"),
            createPermission("SFE_LICENSE_CREATE", "Créer une licence"),
            createPermission("SFE_LICENSE_UPDATE", "Mettre à jour une licence"),
            createPermission("SFE_LICENSE_DELETE", "Supprimer une licence"),
            createPermission("SFE_LICENSE_BULK_DELETE", "Supprimer des licences en masse"),

            // --- GESTION DES RAPPORTS ---
            createPermission("SFE_REPORT_GENERATE", "Générer les rapports X, Z, A"),
            createPermission("SFE_REPORT_VIEW", "Consulter les rapports")
        );

        saveIfAbsent(defaultPermissions);

        log.info("Initialisation des permissions terminée.");
    }

    private void saveIfAbsent(List<Permission> permissions) {
        permissions.forEach(permission -> {
            if (!permissionRepository.existsByName(permission.getName())) {
                permissionRepository.save(permission);
                log.info("Permission créée : {}", permission.getName());
            }
        });
    }

    private Permission createPermission(String name, String description) {
        return Permission.builder()
                .name(name)
                .description(description)
                .build();
    }
}
