package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.enums.CounterType;
import com.afriklonnya.sfe.dev.backend.enums.CustomerType;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.enums.PriceMode;
import com.afriklonnya.sfe.dev.backend.enums.StockMovementType;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Onboarding complet d'un contribuable.
 *
 * CORRECTIFS v2 :
 *  - Vérification IFU + RCCM avant création (évite conflit unique RCCM)
 *  - Re-fetch systématique du taxpayer managé avant chaque sous-initialisation
 *  - REQUIRES_NEW sur chaque sous-étape (isolation transactionnelle)
 *  - Try/catch par étape (une erreur n'abort pas tout)
 *  - saveAndFlush pour forcer le flush immédiat
 *
 * CORRECTIFS v3 :
 *  - Initialisation de 3 factures seed via une boucle (SEED-001 .. SEED-003)
 *  - Aucune variable invoice1/invoice2/invoice3
 *  - Calcul des totaux par stream().reduce() au lieu d'accumulateurs mutables
 *
 * CORRECTIFS v4 :
 *  - 10 factures seed (TEST_SEED-001 .. TEST_SEED-010)
 *  - Chaque facture utilise des articles DIFFÉRENTS (combinaisons variées)
 *  - Nombre de lignes variable (1 à 4) et quantités variées
 *  - Templates déclaratifs (InvoiceSeed / LineSeed) au lieu d'une boucle naïve
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TaxpayerOnboardingInitializer {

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
    private final WithholdingTaxGroupRepository withholdingTaxGroupRepository;
    private final ItemRepository itemRepository;
    private final StockMovementRepository stockMovementRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceLineRepository invoiceLineRepository;
    private final PasswordEncoder passwordEncoder;

    private static final String DEFAULT_IFU = "00047298G";
    private static final String DEFAULT_RCCM = "BF OUA 2024 B 1234";
    private static final String FALLBACK_RCCM = "BF OUA 2026 B 8888";
    private static final String SUPER_ADMIN_PREFIX = "SUPER_ADMIN_";
    private static final String DEFAULT_CURRENCY = "XOF";

    /** Nombre de factures seed à créer. */
    private static final int SEED_INVOICE_COUNT = 10;

    /** Préfixe des numéros de factures de test. */
    private static final String SEED_INVOICE_PREFIX = "TEST_SEED";

    private static final List<AdminConfig> DEFAULT_ADMINS = List.of(
            new AdminConfig("lamine.zoungrana", "laminezoungrana@gmail.com", "+22672000000",
                    "3ZJIf2V0Y3gRVpjrNqthLMT8E0po7hBmlMfDuUwpBl75ZehvYB",
                    "Lamine", "ZOUNGRANA")
    );

    /**
     * Modèles de factures seed : chaque entrée décrit un client (index dans la liste
     * des clients) et une liste de lignes (index d'article + quantité).
     *
     * Objectif : ne PAS se retrouver avec 10 factures contenant les 2 mêmes articles.
     * On fait varier :
     *   - le client (rotation 0..3)
     *   - le nombre de lignes (1 → 4)
     *   - les articles (indices 0..4, tous utilisés)
     *   - les quantités
     *
     * Index articles  : 0=Ordinateur HP, 1=Imprimante Canon, 2=Ramette A4,
     *                   3=Prestation maintenance, 4=Logiciel de gestion
     * Index clients   : 0=Comptant, 1=BIM SARL, 2=Moussa Diallo, 3=Aminata Sawadogo
     */
    private static final List<InvoiceSeed> SEED_INVOICE_TEMPLATES = List.of(
            // ─── TEST_SEED-001 : 1 ligne, article 0 ───
            new InvoiceSeed(0, List.of(
                    new LineSeed(0, BigDecimal.ONE))),

            // ─── TEST_SEED-002 : 1 ligne, article 1, qty 2 ───
            new InvoiceSeed(1, List.of(
                    new LineSeed(1, new BigDecimal("2")))),

            // ─── TEST_SEED-003 : 1 ligne, article 2, qty 10 ───
            new InvoiceSeed(2, List.of(
                    new LineSeed(2, new BigDecimal("10")))),

            // ─── TEST_SEED-004 : 1 ligne, article 3 (prestation), qty 4 ───
            new InvoiceSeed(3, List.of(
                    new LineSeed(3, new BigDecimal("4")))),

            // ─── TEST_SEED-005 : 1 ligne, article 4 (logiciel) ───
            new InvoiceSeed(0, List.of(
                    new LineSeed(4, BigDecimal.ONE))),

            // ─── TEST_SEED-006 : 2 lignes articles 0 + 1 ───
            new InvoiceSeed(1, List.of(
                    new LineSeed(0, new BigDecimal("2")),
                    new LineSeed(1, BigDecimal.ONE))),

            // ─── TEST_SEED-007 : 2 lignes articles 2 + 3 ───
            new InvoiceSeed(2, List.of(
                    new LineSeed(2, new BigDecimal("20")),
                    new LineSeed(3, new BigDecimal("2")))),

            // ─── TEST_SEED-008 : 2 lignes articles 0 + 4 ───
            new InvoiceSeed(3, List.of(
                    new LineSeed(0, BigDecimal.ONE),
                    new LineSeed(4, BigDecimal.ONE))),

            // ─── TEST_SEED-009 : 3 lignes articles 1 + 2 + 3 ───
            new InvoiceSeed(0, List.of(
                    new LineSeed(1, new BigDecimal("3")),
                    new LineSeed(2, new BigDecimal("15")),
                    new LineSeed(3, new BigDecimal("5")))),

            // ─── TEST_SEED-010 : 4 lignes articles 0 + 1 + 2 + 4 ───
            new InvoiceSeed(1, List.of(
                    new LineSeed(0, BigDecimal.ONE),
                    new LineSeed(1, BigDecimal.ONE),
                    new LineSeed(2, new BigDecimal("5")),
                    new LineSeed(4, BigDecimal.ONE)))
    );

    @Transactional
    public void run(String... args) {
        log.info("=== Initialisation complète : Taxpayer + Profil + Users + POS + Clients + MCF + Params + Compteurs + Articles + Factures PENDING_SIGNATURE ===");

        Taxpayer taxpayer = initializeTaxpayer();
        if (taxpayer == null) {
            log.error("Arrêt : contribuable introuvable ou non créé.");
            return;
        }
        final UUID taxpayerId = taxpayer.getId();

        try { initializeSuperAdminProfile(taxpayerId); }
        catch (Exception e) { log.error("Étape 2 échouée : {}", e.getMessage()); }

        try { initializeSuperAdminUsers(); }
        catch (Exception e) { log.error("Étape 3 échouée : {}", e.getMessage()); }

        try { initializePointsOfSale(taxpayerId); }
        catch (Exception e) { log.error("Étape 4 échouée : {}", e.getMessage()); }

        try { initializeCustomers(taxpayerId); }
        catch (Exception e) { log.error("Étape 5 échouée : {}", e.getMessage()); }

        try { initializeMcfConfig(taxpayerId); }
        catch (Exception e) { log.error("Étape 6 échouée : {}", e.getMessage()); }

        try { initializeSystemParameters(); }
        catch (Exception e) { log.error("Étape 7 échouée : {}", e.getMessage()); }

        try { initializeCounters(); }
        catch (Exception e) { log.error("Étape 8 échouée : {}", e.getMessage()); }

        try { initializeItems(taxpayerId); }
        catch (Exception e) { log.error("Étape 9 échouée : {}", e.getMessage()); }

        try { initializeSeedInvoices(taxpayerId); }
        catch (Exception e) { log.error("Étape 10 échouée : {}", e.getMessage()); }

        log.info("=== Initialisation complète terminée avec succès ===");
    }

    // ==================== 1. TAXPAYER ====================

    @Transactional
    protected Taxpayer initializeTaxpayer() {
        log.info("1. Vérification du contribuable (IFU: {} / RCCM: {})...", DEFAULT_IFU, DEFAULT_RCCM);

        Optional<Taxpayer> byIfu = taxpayerRepository.findByIfu(DEFAULT_IFU);
        if (byIfu.isPresent()) {
            log.info("   → Contribuable trouvé par IFU ({}), réutilisé.", DEFAULT_IFU);
            return byIfu.get();
        }

        Optional<Taxpayer> byRccm = taxpayerRepository.findByRccm(DEFAULT_RCCM);
        if (byRccm.isPresent()) {
            Taxpayer existing = byRccm.get();
            log.warn("   ⚠️ RCCM {} déjà utilisé par IFU={}. Réutilisation du taxpayer existant.",
                    DEFAULT_RCCM, existing.getIfu());
            return existing;
        }

        log.info("   → Aucun contribuable trouvé. Création d'un nouveau...");

        Taxpayer taxpayer = Taxpayer.builder()
                .tradeName("Afrik Lonnya SA")
                .ifu(DEFAULT_IFU)
                .rccm(DEFAULT_RCCM)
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
                        .currency(DEFAULT_CURRENCY)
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

        try {
            taxpayer = taxpayerRepository.saveAndFlush(taxpayer);
            log.info("   → Contribuable '{}' créé avec {} compte(s) bancaire(s).",
                    taxpayer.getTradeName(), taxpayer.getBankAccounts().size());
            return taxpayer;
        } catch (Exception e) {
            log.error("   ❌ Impossible de créer le taxpayer : {}", e.getMessage());
            log.warn("   ⚠️ Tentative avec RCCM de secours : {}", FALLBACK_RCCM);
            taxpayer.setRccm(FALLBACK_RCCM);
            try {
                taxpayer = taxpayerRepository.saveAndFlush(taxpayer);
                log.info("   → Contribuable créé avec RCCM de secours : {}", FALLBACK_RCCM);
                return taxpayer;
            } catch (Exception ex) {
                log.error("   ❌ Échec définitif : {}", ex.getMessage());
                return null;
            }
        }
    }

    private Taxpayer fetchManagedTaxpayer(UUID taxpayerId) {
        return taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new IllegalStateException("Taxpayer introuvable : " + taxpayerId));
    }

    // ==================== 2. PROFIL SUPER_ADMIN ====================

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected Profile initializeSuperAdminProfile(UUID taxpayerId) {
        Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);
        String profileName = buildSuperAdminProfileName(taxpayer.getTradeName());
        log.info("2. Vérification du profil {} pour {}...", profileName, taxpayer.getTradeName());

        Optional<Profile> existing = profileRepository.findByNameAndTaxpayer(profileName, taxpayer);
        if (existing.isPresent()) {
            syncPermissions(existing.get());
            return existing.get();
        }

        Set<Permission> allPermissions = getAllPermissions();
        Profile superAdminProfile = Profile.builder()
                .name(profileName)
                .description("Administrateur Suprême (Accès total)")
                .taxpayer(taxpayer)
                .permissions(new HashSet<>(allPermissions))
                .active(true)
                .build();

        superAdminProfile = profileRepository.saveAndFlush(superAdminProfile);
        log.info("   → Profil {} créé avec {} permissions.", profileName, allPermissions.size());
        return superAdminProfile;
    }

    private void syncPermissions(Profile profile) {
        Set<Permission> expected = getAllPermissions();
        if (!profile.getPermissions().equals(expected)) {
            profile.setPermissions(expected);
            profileRepository.save(profile);
            log.info("   → Permissions du profil {} synchronisées ({} perms).",
                    profile.getName(), expected.size());
        }
    }

    private Set<Permission> getAllPermissions() {
        return new HashSet<>(permissionRepository.findAll());
    }

    // ==================== 3. UTILISATEURS ====================

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void initializeSuperAdminUsers() {
        log.info("3. Création des utilisateurs Super Admin...");

        Profile superAdminProfile = profileRepository.findByName("SUPER_ADMIN_AFRIK_LONNYA_SA")
                .orElseGet(() -> profileRepository.findAll().stream()
                        .filter(p -> p.getName().startsWith("SUPER_ADMIN_"))
                        .findFirst()
                        .orElse(null));

        if (superAdminProfile == null) {
            log.warn("   ⚠️ Aucun profil SUPER_ADMIN trouvé, étape ignorée.");
            return;
        }

        for (AdminConfig admin : DEFAULT_ADMINS) {
            try {
                if (userRepository.existsByUsername(admin.username())) {
                    log.debug("   → Utilisateur '{}' existe déjà.", admin.username());
                    continue;
                }
                if (userRepository.existsByPhone(admin.phone())) {
                    log.warn("   ⚠️ Téléphone {} déjà utilisé, utilisateur ignoré.", admin.phone());
                    continue;
                }
                if (userRepository.existsByEmail(admin.email())) {
                    log.warn("   ⚠️ Email {} déjà utilisé, utilisateur ignoré.", admin.email());
                    continue;
                }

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

                userRepository.saveAndFlush(user);
                log.info("   → Utilisateur '{}' créé.", admin.username());
            } catch (Exception e) {
                log.error("   ❌ Échec création user '{}' : {}", admin.username(), e.getMessage());
            }
        }
    }

    private String buildSuperAdminProfileName(String tradeName) {
        if (tradeName == null || tradeName.isBlank()) return SUPER_ADMIN_PREFIX + "DEFAULT";
        String normalized = Normalizer.normalize(tradeName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toUpperCase()
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_+|_+$", "");
        String profileName = SUPER_ADMIN_PREFIX + normalized;
        return profileName.length() > 100 ? profileName.substring(0, 100) : profileName;
    }

    // ==================== 4. POINTS DE VENTE ====================

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void initializePointsOfSale(UUID taxpayerId) {
        log.info("4. Initialisation des points de vente...");
        Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);

        List<PointOfSale> list = Arrays.asList(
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

        for (PointOfSale pos : list) {
            try {
                if (pointOfSaleRepository.existsByTaxpayerIdAndPosCode(taxpayer.getId(), pos.getPosCode())) {
                    log.debug("   → POS '{}' existe déjà.", pos.getName());
                    continue;
                }
                pointOfSaleRepository.saveAndFlush(pos);
                log.info("   → POS créé : {} ({})", pos.getName(), pos.getPosCode());
            } catch (Exception e) {
                log.warn("   ⚠️ Échec création POS '{}' : {}", pos.getName(), e.getMessage());
            }
        }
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

    // ==================== 5. CLIENTS ====================

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void initializeCustomers(UUID taxpayerId) {
        log.info("5. Initialisation des clients...");
        Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);

        List<Customer> customers = Arrays.asList(
                Customer.builder()
                        .taxpayer(taxpayer).customerType(CustomerType.CC)
                        .name("Client comptant - Marché de Sankaryaré")
                        .address("Ouagadougou, Marché de Sankaryaré")
                        .phone("+226 70 11 22 33").email("comptant@sankaryare.bf")
                        .active(true).build(),
                Customer.builder()
                        .taxpayer(taxpayer).customerType(CustomerType.PM)
                        .ifu("00098765B").rccm("BF OUA 2023 B 5678")
                        .name("Société BIM SARL").companyName("BIM SARL")
                        .address("Ouagadougou, Zone industrielle Kossodo")
                        .phone("+226 25 40 50 60").email("contact@bim.bf")
                        .active(true).build(),
                Customer.builder()
                        .taxpayer(taxpayer).customerType(CustomerType.PP)
                        .name("Moussa Diallo").ifu("00123456C")
                        .address("Bobo-Dioulasso, Secteur 3, rue de la Liberté")
                        .phone("+226 70 55 66 77").email("moussa.diallo@email.bf")
                        .active(true).build(),
                Customer.builder()
                        .taxpayer(taxpayer).customerType(CustomerType.PC)
                        .ifu("00112233D").rccm("BF KAY 2022 B 9876")
                        .name("Aminata Sawadogo").companyName("Sawadogo Import-Export")
                        .address("Ouagadougou, Dapoya, Rue du Commerce")
                        .phone("+226 75 88 99 00").email("aminata.sawadogo@import.bf")
                        .active(true).build()
        );

        for (Customer customer : customers) {
            try {
                boolean exists;
                if (customer.getIfu() != null && !customer.getIfu().isEmpty()) {
                    exists = customerRepository.existsByIfu(customer.getIfu());
                } else if (customer.getRccm() != null && !customer.getRccm().isEmpty()) {
                    exists = customerRepository.existsByRccm(customer.getRccm());
                } else {
                    exists = customerRepository.findByTaxpayerId(taxpayer.getId()).stream()
                            .anyMatch(c -> c.getName().equalsIgnoreCase(customer.getName())
                                    && c.getCustomerType() == customer.getCustomerType());
                }

                if (!exists) {
                    customerRepository.saveAndFlush(customer);
                    log.info("   → Client créé : {} ({})", customer.getName(), customer.getCustomerType());
                }
            } catch (Exception e) {
                log.warn("   ⚠️ Échec création client '{}' : {}", customer.getName(), e.getMessage());
            }
        }
    }

    // ==================== 6. CONFIG MCF ====================

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void initializeMcfConfig(UUID taxpayerId) {
        log.info("6. Vérification de la configuration MCF...");
        Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);

        if (mcfConfigRepository.findByTaxpayerId(taxpayer.getId()).isPresent()) {
            log.debug("   → Config MCF déjà existante.");
            return;
        }

        McfConfig config = McfConfig.builder()
                .mode("serial")
                .serialPortName("COM5")
                .serialBaudRate(115200)
                .serialDataBits(8)
                .serialStopBits(1)
                .serialParity("none")
                .networkHost("192.168.1.50")
                .networkPort(8080)
                .networkTimeoutMs(3000)
                .taxpayer(taxpayer)
                .build();

        mcfConfigRepository.saveAndFlush(config);
        log.info("   → Config MCF créée (mode {})", config.getMode());
    }

    // ==================== 7. PARAMÈTRES SYSTÈME ====================

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void initializeSystemParameters() {
        log.info("7. Initialisation des paramètres système...");
        for (Taxpayer taxpayer : taxpayerRepository.findAll()) {
            initSystemParam(taxpayer, "Z_SEQUENCE", 0);
            initSystemParam(taxpayer, "A_SEQUENCE", 0);
            initSystemParam(taxpayer, "LAST_Z_DATE", null);
            initSystemParam(taxpayer, "LAST_A_DATE", null);
        }
    }

    private void initSystemParam(Taxpayer taxpayer, String key, Integer intVal) {
        if (systemParameterRepository.findByTaxpayerIdAndKey(taxpayer.getId(), key).isEmpty()) {
            SystemParameter param = SystemParameter.builder()
                    .taxpayer(taxpayer).key(key).intValue(intVal).build();
            systemParameterRepository.saveAndFlush(param);
        }
    }

    // ==================== 8. COMPTEURS ====================

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void initializeCounters() {
        log.info("8. Initialisation des compteurs...");
        for (Taxpayer taxpayer : taxpayerRepository.findAll()) {
            for (CounterType type : CounterType.values()) {
                if (type.isInvoiceCounter() || type == CounterType.TOTAL_TRANSACTIONS) {
                    if (!counterRepository.existsByTaxpayerIdAndCounterType(taxpayer.getId(), type)) {
                        Counter counter = Counter.builder()
                                .taxpayer(taxpayer).counterType(type).value(0L).build();
                        counterRepository.saveAndFlush(counter);
                    }
                }
            }
        }
    }

    // ==================== 9. ARTICLES ====================

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void initializeItems(UUID taxpayerId) {
        log.info("9. Initialisation des articles...");
        Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);

        TaxGroup defaultTaxGroup = taxGroupRepository.findByLabel("B").orElse(null);
        if (defaultTaxGroup == null) {
            log.warn("   ⚠️ Groupe de taxe 'B' introuvable, étape ignorée.");
            return;
        }

        List<ItemData> items = List.of(
                new ItemData("ART001", "Ordinateur portable HP", ItemType.LOCBIE, "pièce",
                        new BigDecimal("450000.00"), new BigDecimal("15"), "B"),
                new ItemData("ART002", "Imprimante laser Canon", ItemType.LOCBIE, "pièce",
                        new BigDecimal("120000.00"), new BigDecimal("10"), "B"),
                new ItemData("ART003", "Ramette papier A4", ItemType.LOCBIE, "ramette",
                        new BigDecimal("3500.00"), new BigDecimal("200"), "B"),
                new ItemData("ART004", "Prestation de maintenance", ItemType.LOCSER, "heure",
                        new BigDecimal("25000.00"), new BigDecimal("0"), "B"),
                new ItemData("ART005", "Logiciel de gestion", ItemType.IMPBIE, "licence",
                        new BigDecimal("800000.00"), new BigDecimal("5"), "B")
        );

        for (ItemData data : items) {
            try {
                createItemIfNotExists(taxpayer, defaultTaxGroup, data);
            } catch (Exception e) {
                log.warn("   ⚠️ Échec création article '{}' : {}", data.itemCode(), e.getMessage());
            }
        }
    }

    private void createItemIfNotExists(Taxpayer taxpayer, TaxGroup defaultTaxGroup, ItemData data) {
        if (itemRepository.existsByTaxpayerIdAndItemCode(taxpayer.getId(), data.itemCode())) {
            log.debug("   → Article '{}' existe déjà.", data.itemCode());
            return;
        }

        TaxGroup taxGroup = taxGroupRepository.findByLabel(data.taxGroupLabel())
                .orElse(defaultTaxGroup);

        Item item = Item.builder()
                .itemCode(data.itemCode())
                .designation(data.designation())
                .itemType(data.itemType())
                .unitOfMeasure(data.unitOfMeasure())
                .unitPriceHT(data.unitPriceHT())
                .defaultTaxGroup(taxGroup)
                .defaultSpecificTax(BigDecimal.ZERO)
                .stockQuantity(data.stockQuantity())
                .taxpayer(taxpayer)
                .build();

        item = itemRepository.saveAndFlush(item);
        log.info("   → Article créé : {} - {} (stock: {})",
                item.getItemCode(), item.getDesignation(), item.getStockQuantity());

        StockMovement movement = StockMovement.builder()
                .item(item)
                .movementType(StockMovementType.ADJUST)
                .quantity(data.stockQuantity())
                .stockAfter(data.stockQuantity())
                .reference("INIT")
                .note("Stock initial")
                .build();
        stockMovementRepository.saveAndFlush(movement);
    }

    // ==================== 10. FACTURES DE TEST (x10) ====================

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void initializeSeedInvoices(UUID taxpayerId) {
        log.info("10. Initialisation de {} factures PENDING_SIGNATURE (contenu varié)...", SEED_INVOICE_COUNT);
        final Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);
        final int currentYear = LocalDateTime.now().getYear();

        // ─── Récupération des prérequis (une seule fois) ───
        final PointOfSale pos = pointOfSaleRepository
                .findByTaxpayerIdAndDeletedFalse(taxpayer.getId())
                .stream().findFirst().orElse(null);
        final List<Customer> customers = customerRepository.findByTaxpayerId(taxpayer.getId());
        final TaxGroup taxGroup = taxGroupRepository.findByLabel("B").orElse(null);
        final WithholdingTaxGroup psvbGroup = withholdingTaxGroupRepository.findByLabel("A").orElse(null);
        final List<Item> items = itemRepository.findByTaxpayerId(taxpayer.getId());

        if (pos == null || customers.isEmpty() || taxGroup == null
                || psvbGroup == null || items.size() < 5) {
            log.warn("   ⚠️ Prérequis manquants (pos={}, clients={}, taxGroup={}, psvb={}, items={}), étape ignorée.",
                    pos != null, customers.size(), taxGroup != null, psvbGroup != null, items.size());
            return;
        }

        // ─── Parcours des templates : 1 template = 1 facture ───
        for (int i = 0; i < SEED_INVOICE_COUNT; i++) {
            final InvoiceSeed seed = SEED_INVOICE_TEMPLATES.get(i);
            final String invoiceNumber = String.format("%s-%03d", SEED_INVOICE_PREFIX, i + 1);

            if (invoiceRepository.existsByInvoiceNumberAndYear(invoiceNumber, currentYear)) {
                log.debug("   → Facture '{}' ({}) existe déjà.", invoiceNumber, currentYear);
                continue;
            }

            try {
                final Customer customer = customers.get(seed.customerIndex() % customers.size());
                final Invoice saved = buildAndSaveSeedInvoice(
                        taxpayer, pos, customer, taxGroup, psvbGroup,
                        items, seed.lines(), invoiceNumber, currentYear);

                log.info("   → Facture '{}' créée ({}, {} ligne(s), client='{}') - HT: {} / TVA: {} / TTC: {}",
                        saved.getInvoiceNumber(), saved.getStatus(), saved.getLines().size(),
                        customer.getName(),
                        saved.getTotalHT(), saved.getTotalVAT(), saved.getTotalTTC());
            } catch (Exception e) {
                log.warn("   ⚠️ Échec création facture '{}' : {}", invoiceNumber, e.getMessage());
            }
        }
    }

    /**
     * Construit et persiste une facture PENDING_SIGNATURE à partir d'un template
     * de lignes (article + quantité). Les articles et quantités sont donc
     * DIFFÉRENTS d'une facture à l'autre.
     *
     * Aucun accumulateur mutable : les totaux sont calculés par stream().reduce().
     */
    private Invoice buildAndSaveSeedInvoice(Taxpayer taxpayer,
                                            PointOfSale pos,
                                            Customer customer,
                                            TaxGroup taxGroup,
                                            WithholdingTaxGroup psvbGroup,
                                            List<Item> items,
                                            List<LineSeed> lineSeeds,
                                            String invoiceNumber,
                                            int year) {

        final Invoice invoice = Invoice.builder()
                .invoiceNumber(invoiceNumber)
                .year(year)
                .invoiceType(InvoiceType.FV)
                .duplicate(false)
                .issueDateTime(LocalDateTime.now())
                .operatorName("SYSTEM")
                .taxpayer(taxpayer)
                .pointOfSale(pos)
                .customer(customer)
                .priceMode(PriceMode.HT)
                .status(InvoiceStatus.PENDING_SIGNATURE)
                .taxGroup(taxGroup)
                .psvbGroup(psvbGroup)
                .lines(new ArrayList<>())
                .payments(new ArrayList<>())
                .build();

        final BigDecimal vatRate = taxGroup.getVatRate() != null ? taxGroup.getVatRate() : BigDecimal.ZERO;
        final BigDecimal hundred = new BigDecimal("100");

        // ─── Construction des lignes selon le template (articles variés) ───
        final List<InvoiceLine> lines = IntStream.range(0, lineSeeds.size())
                .mapToObj(idx -> {
                    final LineSeed ls = lineSeeds.get(idx);
                    final Item item = items.get(ls.itemIndex() % items.size());
                    final BigDecimal qty = ls.quantity();
                    final BigDecimal unitPriceHT = item.getUnitPriceHT() != null
                            ? item.getUnitPriceHT() : BigDecimal.ZERO;

                    final BigDecimal lineAmountHT = qty.multiply(unitPriceHT)
                            .setScale(4, RoundingMode.HALF_UP);
                    final BigDecimal vatAmount = lineAmountHT.multiply(vatRate)
                            .divide(hundred, 4, RoundingMode.HALF_UP);
                    final BigDecimal lineAmountTTC = lineAmountHT.add(vatAmount)
                            .setScale(4, RoundingMode.HALF_UP);

                    return InvoiceLine.builder()
                            .lineNumber(idx + 1)
                            .itemCode(item.getItemCode())
                            .itemDesignation(item.getDesignation())
                            .itemType(item.getItemType())
                            .quantity(qty)
                            .unitPriceHT(unitPriceHT)
                            .discountAmount(BigDecimal.ZERO)
                            .vatRate(vatRate)
                            .vatAmount(vatAmount)
                            .specificTax(BigDecimal.ZERO)
                            .lineAmountHT(lineAmountHT)
                            .lineAmountTTC(lineAmountTTC)
                            .item(item)
                            .invoice(invoice)
                            .build();
                })
                .collect(Collectors.toList());

        invoice.getLines().addAll(lines);

        // ─── Totaux calculés par réduction (pas de variable mutable) ───
        invoice.setTotalHT(lines.stream()
                .map(InvoiceLine::getLineAmountHT)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP));
        invoice.setTotalVAT(lines.stream()
                .map(InvoiceLine::getVatAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP));
        invoice.setTotalTTC(lines.stream()
                .map(InvoiceLine::getLineAmountTTC)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP));

        invoice.setTimbreQuittance(BigDecimal.ZERO);
        invoice.setTotalAmountInWords("Facture de test " + invoiceNumber);

        return invoiceRepository.saveAndFlush(invoice);
    }

    // ==================== RECORDS ====================

    private record AdminConfig(String username, String email, String phone, String rawPassword,
                               String firstName, String lastName) {}

    private record ItemData(String itemCode, String designation, ItemType itemType,
                            String unitOfMeasure, BigDecimal unitPriceHT,
                            BigDecimal stockQuantity, String taxGroupLabel) {}

    /** Décrit une ligne seed : index d'article dans la liste + quantité. */
    private record LineSeed(int itemIndex, BigDecimal quantity) {}

    /** Décrit une facture seed : client ciblé + liste de lignes. */
    private record InvoiceSeed(int customerIndex, List<LineSeed> lines) {}
}
