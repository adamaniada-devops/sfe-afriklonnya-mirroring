package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.enums.CounterType;
import com.afriklonnya.sfe.dev.backend.enums.CustomerType;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.enums.StockMovementType;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
    private final PointOfSaleRepository pointOfSaleRepository;
    private final CustomerRepository customerRepository;
    private final McfConfigRepository mcfConfigRepository;
    private final SystemParameterRepository systemParameterRepository;
    private final CounterRepository counterRepository;
    private final TaxGroupRepository taxGroupRepository;
    private final ItemRepository itemRepository;
    private final StockMovementRepository stockMovementRepository;
    private final PasswordEncoder passwordEncoder;

    private static final String DEFAULT_IFU = "00012345A";
    private static final String SUPER_ADMIN_PREFIX = "SUPER_ADMIN_";

    private static final String LICENSE_VIEW_PERMISSION = "SFE_LICENSE_VIEW";
    private static final String TAXPAYER_VIEW_PERMISSION = "SFE_TAXPAYER_VIEW";
    private static final String LICENSE_PREFIX = "SFE_LICENSE_";
    private static final String TAXPAYER_PREFIX = "SFE_TAXPAYER_";

    private static final String TVA_REGIME_DEROGATOIRE = "TVA régime dérogatoire";

    private static final List<AdminConfig> DEFAULT_ADMINS = List.of(
            new AdminConfig("lamine.zoungrana", "laminezoungrana@gmail.com", "+22672000000", "3ZJIf2V0Y3gRVpjrNqthLMT8E0po7hBmlMfDuUwpBl75ZehvYB", "Lamine", "ZOUNGRANA"),
            new AdminConfig("abdoulaye.compaore", "abdoulayecompaore@gmail.com", "+22672000000", "lkqXSYEcjMsMnAnCAHcHT6QjTwTVDf", "Abdoulaye", "COMPAORE")
    );

    @Override
    @Transactional
    public void run(String... args) {
        log.info("=== Initialisation complète : Taxpayer + Profil + Utilisateurs + POS + Clients + MCF + Paramètres + Compteurs + TVA + Articles ===");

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

        initializePointsOfSale(taxpayer);
        initializeCustomers(taxpayer);
        initializeMcfConfig(taxpayer);
        initializeSystemParameters();
        initializeCounters();
        initializeTaxGroups();
        initializeItems(taxpayer);

        log.info("=== Initialisation complète terminée avec succès ===");
    }

    // ==================== 1. TAXPAYER ====================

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

    // ==================== 2. PROFIL SUPER_ADMIN ====================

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
                    return true;
                })
                .collect(Collectors.toList());
    }

    // ==================== 3. UTILISATEURS SUPER_ADMIN ====================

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

    // ==================== 4. POINTS DE VENTE ====================

    private void initializePointsOfSale(Taxpayer taxpayer) {
        log.info("4. Initialisation des points de vente...");

        List<PointOfSale> defaultPointsOfSale = Arrays.asList(
                buildPointOfSale(taxpayer, "Boutique Centrale Ouaga 2000", "BOUTIQUE_CENTRALE",
                        "Ouagadougou, Avenue Kwamé Nkrumah, face à la BCEAO",
                        "1234", "056", "0789", "+226 70 12 34 56"),
                buildPointOfSale(taxpayer, "Dépôt Rapidité - Pissy", "D_P_T_RAPIDIT_PISSY",
                        "Ouagadougou, Secteur 27, Pissy, rue de l'industrialisation",
                        "5678", "123", "4567", "+226 70 98 76 54"),
                buildPointOfSale(taxpayer, "Boutique Zogona Express", "BOUTIQUE_ZOGONA_EXPRESS",
                        "Ouagadougou, Zogona, près du marché",
                        "9012", "789", "1234", "+226 75 44 33 22")
        );

        savePointsOfSaleIfAbsent(defaultPointsOfSale);
        log.info("Initialisation des points de vente terminée.");
    }

    private PointOfSale buildPointOfSale(Taxpayer taxpayer, String name, String posCode, String address,
                                         String section, String block, String plot, String phone) {
        return PointOfSale.builder()
                .taxpayer(taxpayer)
                .name(name)
                .posCode(posCode)
                .physicalAddress(address)
                .section(section)
                .blockNumber(block)
                .plotNumber(plot)
                .phone(phone)
                .active(true)
                .build();
    }

    private void savePointsOfSaleIfAbsent(List<PointOfSale> pointsOfSale) {
        pointsOfSale.forEach(pos -> {
            try {
                boolean existsActive = pointOfSaleRepository.existsByTaxpayerIdAndPosCode(
                        pos.getTaxpayer().getId(),
                        pos.getPosCode()
                );
                if (existsActive) {
                    log.info("Point de vente existe déjà : {} (Code: {}) - Ignoré", pos.getName(), pos.getPosCode());
                    return;
                }
                pointOfSaleRepository.save(pos);
                log.info("Point de vente créé : {} (Code: {})", pos.getName(), pos.getPosCode());
            } catch (Exception e) {
                log.warn("Impossible d'initialiser le point de vente {} (Code: {}) : {}",
                        pos.getName(), pos.getPosCode(), e.getMessage());
            }
        });
    }

    // ==================== 5. CLIENTS ====================

    private void initializeCustomers(Taxpayer taxpayer) {
        log.info("5. Initialisation des clients...");

        List<Customer> defaultCustomers = Arrays.asList(
                Customer.builder()
                        .taxpayer(taxpayer)
                        .customerType(CustomerType.CC)
                        .name("Client comptant - Marché de Sankaryaré")
                        .address("Ouagadougou, Marché de Sankaryaré")
                        .phone("+226 70 11 22 33")
                        .email("comptant@sankaryare.bf")
                        .active(true)
                        .build(),

                Customer.builder()
                        .taxpayer(taxpayer)
                        .customerType(CustomerType.PM)
                        .ifu("00098765B")
                        .rccm("BF OUA 2023 B 5678")
                        .name("Société BIM SARL")
                        .companyName("BIM SARL")
                        .address("Ouagadougou, Zone industrielle Kossodo")
                        .phone("+226 25 40 50 60")
                        .email("contact@bim.bf")
                        .active(true)
                        .build(),

                Customer.builder()
                        .taxpayer(taxpayer)
                        .customerType(CustomerType.PP)
                        .name("Moussa Diallo")
                        .ifu("00123456C")
                        .address("Bobo-Dioulasso, Secteur 3, rue de la Liberté")
                        .phone("+226 70 55 66 77")
                        .email("moussa.diallo@email.bf")
                        .active(true)
                        .build(),

                Customer.builder()
                        .taxpayer(taxpayer)
                        .customerType(CustomerType.PC)
                        .ifu("00112233D")
                        .rccm("BF KAY 2022 B 9876")
                        .name("Aminata Sawadogo")
                        .companyName("Sawadogo Import-Export")
                        .address("Ouagadougou, Dapoya, Rue du Commerce")
                        .phone("+226 75 88 99 00")
                        .email("aminata.sawadogo@import.bf")
                        .active(true)
                        .build()
        );

        saveCustomersIfAbsent(defaultCustomers);
        log.info("Initialisation des clients terminée.");
    }

    private void saveCustomersIfAbsent(List<Customer> customers) {
        customers.forEach(customer -> {
            try {
                boolean exists = false;
                if (customer.getIfu() != null && !customer.getIfu().isEmpty()) {
                    exists = customerRepository.existsByIfu(customer.getIfu());
                } else if (customer.getRccm() != null && !customer.getRccm().isEmpty()) {
                    exists = customerRepository.existsByRccm(customer.getRccm());
                } else {
                    exists = customerRepository.findByTaxpayerId(customer.getTaxpayer().getId())
                            .stream()
                            .anyMatch(c -> c.getName().equalsIgnoreCase(customer.getName())
                                    && c.getCustomerType() == customer.getCustomerType());
                }

                if (!exists) {
                    customerRepository.save(customer);
                    log.info("Client créé : {} (Type: {})", customer.getName(), customer.getCustomerType());
                } else {
                    log.debug("Client {} (Type: {}) existe déjà.", customer.getName(), customer.getCustomerType());
                }
            } catch (Exception e) {
                log.error("Erreur lors de la création du client {} : {}", customer.getName(), e.getMessage(), e);
            }
        });
    }

    // ==================== 6. CONFIGURATION MCF ====================

    private void initializeMcfConfig(Taxpayer taxpayer) {
        log.info("6. Vérification de la configuration MCF par défaut...");

        if (mcfConfigRepository.findByTaxpayerId(taxpayer.getId()).isEmpty()) {
            McfConfig defaultConfig = McfConfig.builder()
                    .mode("serial")
                    .serialPortName("COM3")
                    .serialBaudRate(115200)
                    .serialDataBits(8)
                    .serialStopBits(1)
                    .serialParity("none")
                    .networkHost("192.168.1.50")
                    .networkPort(8080)
                    .networkTimeoutMs(3000)
                    .taxpayer(taxpayer)
                    .build();

            mcfConfigRepository.save(defaultConfig);
            log.info("Configuration MCF par défaut créée pour {} (mode {})",
                    taxpayer.getTradeName(), defaultConfig.getMode());
        } else {
            log.info("Configuration MCF déjà existante pour {}.", taxpayer.getTradeName());
        }
    }

    // ==================== 7. PARAMÈTRES SYSTÈME ====================

    private void initializeSystemParameters() {
        log.info("7. Initialisation des paramètres système...");
        taxpayerRepository.findAll().forEach(taxpayer -> {
            initSystemParam(taxpayer, "Z_SEQUENCE", 0);
            initSystemParam(taxpayer, "A_SEQUENCE", 0);
            initSystemParam(taxpayer, "LAST_Z_DATE", null);
            initSystemParam(taxpayer, "LAST_A_DATE", null);
        });
    }

    private void initSystemParam(Taxpayer taxpayer, String key, Integer intVal) {
        if (systemParameterRepository.findByTaxpayerIdAndKey(taxpayer.getId(), key).isEmpty()) {
            SystemParameter param = SystemParameter.builder()
                    .taxpayer(taxpayer)
                    .key(key)
                    .intValue(intVal)
                    .build();
            systemParameterRepository.save(param);
            log.debug("Paramètre système créé : {} pour {}", key, taxpayer.getTradeName());
        }
    }

    // ==================== 8. COMPTEURS ====================

    private void initializeCounters() {
        log.info("8. Initialisation des compteurs pour tous les contribuables...");
        taxpayerRepository.findAll().forEach(this::initializeCountersForTaxpayer);
    }

    private void initializeCountersForTaxpayer(Taxpayer taxpayer) {
        for (CounterType type : CounterType.values()) {
            if (type.isInvoiceCounter() || type == CounterType.TOTAL_TRANSACTIONS) {
                if (!counterRepository.existsByTaxpayerIdAndCounterType(taxpayer.getId(), type)) {
                    Counter counter = Counter.builder()
                            .taxpayer(taxpayer)
                            .counterType(type)
                            .value(0L)
                            .build();
                    counterRepository.save(counter);
                    log.debug("Compteur {} créé pour {}", type.getCode(), taxpayer.getTradeName());
                }
            }
        }
    }

    // ==================== 9. GROUPES DE TAXATION (TVA) ====================

    private void initializeTaxGroups() {
        log.info("9. Initialisation des groupes de taxation (TVA)...");

        List<TaxGroupData> groups = List.of(
                new TaxGroupData("Groupe A", "A", "Exonéré", 0.0),
                new TaxGroupData("Groupe B", "B", "TVA taxable 1", 18.0),
                new TaxGroupData("Groupe C", "C", "TVA taxable 2", 10.0),
                new TaxGroupData("Groupe D", "D", "Exportation de produits taxables", 0.0),
                new TaxGroupData("Groupe E", "E", TVA_REGIME_DEROGATOIRE, 0.0),
                new TaxGroupData("Groupe F", "F", TVA_REGIME_DEROGATOIRE, 18.0),
                new TaxGroupData("Groupe G", "G", TVA_REGIME_DEROGATOIRE, 10.0),
                new TaxGroupData("Groupe H", "H", "Régime synthétique", 0.0),
                new TaxGroupData("Groupe I", "I", "Consignation d'emballage", 0.0),
                new TaxGroupData("Groupe J", "J", "Dépôts, garantie et caution", 0.0),
                new TaxGroupData("Groupe K", "K", "Débours", 0.0),
                new TaxGroupData("Groupe L", "L", "TDT - Taxe de développement touristique", 10.0),
                new TaxGroupData("Groupe M", "M", "Taxe de séjour hôtelier perçue par les communes", 10.0),
                new TaxGroupData("Groupe N", "N", "PBA - Droits fixes en fonction de la destination et de la classe", 0.0),
                new TaxGroupData("Groupe O", "O", "Réservé", 0.0),
                new TaxGroupData("Groupe P", "P", "Réservé", 0.0)
        );

        for (TaxGroupData data : groups) {
            createTaxGroupIfNotExists(data);
        }
    }

    private void createTaxGroupIfNotExists(TaxGroupData data) {
        if (!taxGroupRepository.existsByLabel(data.label())) {
            TaxGroup taxGroup = TaxGroup.builder()
                    .name(data.name())
                    .label(data.label())
                    .description(data.description())
                    .vatRate(BigDecimal.valueOf(data.rate()))
                    .build();

            taxGroupRepository.save(taxGroup);
            log.debug("Groupe de taxation '{}' créé.", data.label());
        }
    }

    // ==================== 10. ARTICLES ET STOCKS ====================

    private void initializeItems(Taxpayer taxpayer) {
        log.info("10. Initialisation des articles et de leurs stocks...");

        // Récupérer un groupe de taxe par défaut (B = TVA 18%)
        TaxGroup defaultTaxGroup = taxGroupRepository.findByLabel("B")
                .orElseThrow(() -> new IllegalStateException("Groupe de taxe 'B' introuvable. Assurez-vous que les groupes de taxation sont initialisés."));

        List<ItemData> items = List.of(
                new ItemData("ART001", "Ordinateur portable HP", ItemType.LOCBIE, "pièce", new BigDecimal("450000.00"), new BigDecimal("15"), "B", new BigDecimal("0")),
                new ItemData("ART002", "Imprimante laser Canon", ItemType.LOCBIE, "pièce", new BigDecimal("120000.00"), new BigDecimal("10"), "B", new BigDecimal("0")),
                new ItemData("ART003", "Ramette papier A4", ItemType.LOCBIE, "ramette", new BigDecimal("3500.00"), new BigDecimal("200"), "B", new BigDecimal("0")),
                new ItemData("ART004", "Prestation de service - Maintenance", ItemType.LOCSER, "heure", new BigDecimal("25000.00"), new BigDecimal("0"), "B", new BigDecimal("0")),
                new ItemData("ART005", "Logiciel de gestion", ItemType.IMPBIE, "licence", new BigDecimal("800000.00"), new BigDecimal("5"), "B", new BigDecimal("0"))
        );

        for (ItemData data : items) {
            createItemIfNotExists(taxpayer, defaultTaxGroup, data);
        }

        log.info("Initialisation des articles terminée.");
    }

    private void createItemIfNotExists(Taxpayer taxpayer, TaxGroup defaultTaxGroup, ItemData data) {
        if (itemRepository.existsByItemCode(data.itemCode())) {
            log.debug("Article '{}' existe déjà.", data.itemCode());
            return;
        }

        // Récupérer le groupe de taxe spécifié dans les données
        TaxGroup taxGroup = taxGroupRepository.findByLabel(data.taxGroupLabel())
                .orElse(defaultTaxGroup);

        Item item = Item.builder()
                .itemCode(data.itemCode())
                .designation(data.designation())
                .itemType(data.itemType())
                .unitOfMeasure(data.unitOfMeasure())
                .unitPriceHT(data.unitPriceHT())
                .defaultTaxGroup(taxGroup)
                .defaultSpecificTax(data.defaultSpecificTax())
                .stockQuantity(data.stockQuantity())
                .taxpayer(taxpayer)
                .build();

        item = itemRepository.save(item);
        log.info("Article créé : {} - {} (stock initial: {})", item.getItemCode(), item.getDesignation(), item.getStockQuantity());

        // Créer un mouvement de stock initial pour tracer l'entrée en stock
        StockMovement initialMovement = StockMovement.builder()
                .item(item)
                .movementType(StockMovementType.ADJUST)
                .quantity(data.stockQuantity())
                .stockAfter(data.stockQuantity())
                .reference("INIT")
                .note("Stock initial à la création de l'article")
                .build();

        stockMovementRepository.save(initialMovement);
        log.debug("Mouvement de stock initial créé pour l'article {} (quantité: {})", item.getItemCode(), data.stockQuantity());
    }

    // ==================== RECORDS INTERNES ====================

    private record AdminConfig(String username, String email, String phone, String rawPassword,
                               String firstName, String lastName) {
    }

    private record TaxGroupData(String name, String label, String description, double rate) {
    }

    private record ItemData(String itemCode, String designation, ItemType itemType, String unitOfMeasure,
                            BigDecimal unitPriceHT, BigDecimal stockQuantity, String taxGroupLabel,
                            BigDecimal defaultSpecificTax) {
    }
}
