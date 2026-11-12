package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.enums.AvoirNature;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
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
 * <p><b>CORRECTIFS v2</b> :</p>
 * <ul>
 *   <li>Vérification IFU + RCCM avant création (évite conflit unique RCCM)</li>
 *   <li>Re-fetch systématique du taxpayer managé avant chaque sous-initialisation</li>
 *   <li>Try/catch par étape (une erreur n'abort pas tout)</li>
 *   <li>saveAndFlush pour forcer le flush immédiat</li>
 * </ul>
 *
 * <p><b>CORRECTIFS v3</b> :</p>
 * <ul>
 *   <li>Calcul des totaux par stream().reduce() au lieu d'accumulateurs mutables</li>
 * </ul>
 *
 * <p><b>CORRECTIFS v4</b> :</p>
 * <ul>
 *   <li>10 factures seed</li>
 *   <li>Chaque facture utilise des articles DIFFÉRENTS (combinaisons variées)</li>
 *   <li>Templates déclaratifs (InvoiceSeed / LineSeed)</li>
 * </ul>
 *
 * <p><b>CORRECTIFS v5 (critique)</b> :</p>
 * <ul>
 *   <li><b>Self-injection Spring</b> : sans ce proxy, les appels internes
 *       {@code this.initializeXxx()} ne passent PAS par l'infrastructure AOP
 *       et la propagation {@link Propagation#REQUIRES_NEW} est silencieusement
 *       ignorée.</li>
 *   <li>Méthodes {@code protected} → {@code public}.</li>
 *   <li>Plus de nom de profil hardcodé ({@code SUPER_ADMIN_AFRIK_LONNYA_SA}).</li>
 *   <li>{@code SEED_INVOICE_COUNT} dérivé de la taille de la liste.</li>
 *   <li>Rotation multi-PDV des factures seed + tri déterministe des articles.</li>
 *   <li>Suppression de {@code invoiceLineRepository} (jamais utilisé).</li>
 * </ul>
 *
 * <p><b>CORRECTIFS v6</b> :</p>
 * <ul>
 *   <li>Exclusion de certaines permissions sensibles du profil
 *       {@code SUPER_ADMIN_<TRADE_NAME>} : permissions, contribuables et licences.</li>
 * </ul>
 *
 * <p><b>CORRECTIFS v7</b> :</p>
 * <ul>
 *   <li><b>Articles représentatifs d'Afrik Lonnya SA</b> : solutions solaires
 *       (panneaux, lampes, kits d'électrification), informatique (ordinateurs,
 *       serveurs, licences SFE), réseaux &amp; télécoms (installation, étude
 *       énergétique), maintenance. 8 articles au lieu de 5.</li>
 *   <li><b>Numérotation des factures seed alignée sur {@code InvoiceV1Service}</b> :
 *       format {@code {TYPE_CODE}-{ANNÉE}-{6 chiffres}} (ex. {@code FV-2026-900001}).
 *       Plage dédiée {@code 900001+} pour éviter toute collision avec les
 *       factures réelles (qui commencent à {@code 000001}).</li>
 *   <li>Templates seed réadaptés aux 8 articles Afrik Lonnya.</li>
 * </ul>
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
    private final PasswordEncoder passwordEncoder;

    /**
     * Auto-injection du proxy Spring.
     *
     * <p>Sans ce proxy, un appel {@code this.initializeXxx()} contourne
     * l'infrastructure AOP et la propagation {@code REQUIRES_NEW} n'est
     * JAMAIS appliquée.</p>
     */
    @Lazy
    @Autowired
    private TaxpayerOnboardingInitializer self;

    // ══════════════════════════════════════════════════════════════
    // Constantes
    // ══════════════════════════════════════════════════════════════

    private static final String DEFAULT_IFU         = "00047298G";
    private static final String DEFAULT_RCCM        = "BF OUA 2024 B 1234";
    private static final String FALLBACK_RCCM       = "BF OUA 2026 B 8888";
    private static final String SUPER_ADMIN_PREFIX  = "SUPER_ADMIN_";
    private static final String DEFAULT_CURRENCY    = "XOF";

    /**
     * Plage de séquence dédiée aux factures seed.
     *
     * <p>Les factures réelles commencent à {@code 000001} via
     * {@code InvoiceV1Service.computeNextInvoiceNumber()}. Les seeds sont
     * émises à partir de {@code 900001} pour rester identifiables et ne
     * jamais entrer en collision avec la séquence métier.</p>
     */
    private static final int SEED_INVOICE_SEQUENCE_START = 900001;

    /**
     * Permissions qui ne doivent PAS être attribuées au profil
     * {@code SUPER_ADMIN_<TRADE_NAME>} d'un contribuable.
     */
    private static final Set<String> EXCLUDED_PERMISSIONS = Set.of(
            "SFE_PERMISSION_CREATE",
            "SFE_PERMISSION_UPDATE",
            "SFE_PERMISSION_DELETE",
            "SFE_PERMISSION_BULK_DELETE",
            "SFE_TAXPAYER_CREATE",
            "SFE_TAXPAYER_DELETE",
            "SFE_TAXPAYER_BULK_DELETE",
            "SFE_LICENSE_CREATE",
            "SFE_LICENSE_UPDATE",
            "SFE_LICENSE_DELETE",
            "SFE_LICENSE_BULK_DELETE"
    );

    private static final List<AdminConfig> DEFAULT_ADMINS = List.of(
            new AdminConfig("lamine.zoungrana", "laminezoungrana@gmail.com", "+22672000000",
                    "3ZJIf2V0Y3gRVpjrNqthLMT8E0po7hBmlMfDuUwpBl75ZehvYB",
                    "Lamine", "ZOUNGRANA")
    );

    /**
     * Modèles de factures seed.
     *
     * <p>Index articles (dans l'ordre de {@code itemCode} trié croissant) :</p>
     * <ul>
     *   <li>0 = ART001 Panneau solaire photovoltaïque 400W</li>
     *   <li>1 = ART002 Lampe solaire LED éclairage public</li>
     *   <li>2 = ART003 Kit d'électrification rurale</li>
     *   <li>3 = ART004 Ordinateur portable professionnel</li>
     *   <li>4 = ART005 Serveur Dell PowerEdge</li>
     *   <li>5 = ART006 Licence logicielle SFE</li>
     *   <li>6 = ART007 Prestation d'installation réseau</li>
     *   <li>7 = ART008 Étude et audit énergétique</li>
     * </ul>
     *
     * <p>Index clients : 0=Comptant, 1=BIM SARL, 2=Moussa Diallo, 3=Aminata Sawadogo.</p>
     */
    private static final List<InvoiceSeed> SEED_INVOICE_TEMPLATES = List.of(
            // 1. Vente d'un panneau solaire seul
            new InvoiceSeed(0, List.of(new LineSeed(0, BigDecimal.ONE))),
            // 2. Vente de 2 lampes solaires
            new InvoiceSeed(1, List.of(new LineSeed(1, new BigDecimal("2")))),
            // 3. 10 kits d'électrification rurale
            new InvoiceSeed(2, List.of(new LineSeed(2, new BigDecimal("10")))),
            // 4. 4 ordinateurs portables
            new InvoiceSeed(3, List.of(new LineSeed(3, new BigDecimal("4")))),
            // 5. 1 serveur Dell
            new InvoiceSeed(0, List.of(new LineSeed(4, BigDecimal.ONE))),
            // 6. 2 licences SFE + 1 prestation d'installation réseau
            new InvoiceSeed(1, List.of(
                    new LineSeed(5, new BigDecimal("2")),
                    new LineSeed(6, BigDecimal.ONE))),
            // 7. 3 études énergétiques + 5 panneaux solaires
            new InvoiceSeed(2, List.of(
                    new LineSeed(7, new BigDecimal("3")),
                    new LineSeed(0, new BigDecimal("5")))),
            // 8. 1 ordinateur + 1 licence SFE
            new InvoiceSeed(3, List.of(
                    new LineSeed(3, BigDecimal.ONE),
                    new LineSeed(5, BigDecimal.ONE))),
            // 9. Mix solaire : 3 lampes + 4 kits + 2 installations réseau
            new InvoiceSeed(0, List.of(
                    new LineSeed(1, new BigDecimal("3")),
                    new LineSeed(2, new BigDecimal("4")),
                    new LineSeed(6, new BigDecimal("2")))),
            // 10. Mix complet IT + énergie
            new InvoiceSeed(1, List.of(
                    new LineSeed(0, BigDecimal.ONE),
                    new LineSeed(3, BigDecimal.ONE),
                    new LineSeed(4, BigDecimal.ONE),
                    new LineSeed(5, BigDecimal.ONE)))
    );

    /** Nombre de factures seed = taille de la liste (source unique de vérité). */
    private static final int SEED_INVOICE_COUNT = SEED_INVOICE_TEMPLATES.size();

    /**
     * Modèles des factures seed des autres types (FT, EV, ET, FA, EA).
     *
     * <p>Clients : cf. index ci-dessus. Pour un avoir, {@code referenceType} et
     * {@code referenceSeq} désignent la facture d'origine (FA → FV, EA → EV) ;
     * un avoir RRR n'a pas de facture d'origine ({@code "RRR"}).</p>
     */
    private static final List<TypedInvoiceSeed> SEED_TYPED_INVOICE_TEMPLATES = List.of(
            // FT — facture d'acompte (BIM SARL)
            new TypedInvoiceSeed(InvoiceType.FT, 1,
                    List.of(new LineSeed(2, new BigDecimal("3"))), null, null, -1),
            // EV — vente à l'exportation (Sawadogo Import-Export)
            new TypedInvoiceSeed(InvoiceType.EV, 3,
                    List.of(new LineSeed(3, new BigDecimal("2")), new LineSeed(4, BigDecimal.ONE)), null, null, -1),
            // ET — acompte à l'exportation
            new TypedInvoiceSeed(InvoiceType.ET, 3,
                    List.of(new LineSeed(4, BigDecimal.ONE)), null, null, -1),
            // FA — avoir de correction sur la FV seed n°2 (2 lampes)
            new TypedInvoiceSeed(InvoiceType.FA, 1,
                    List.of(new LineSeed(1, BigDecimal.ONE)), AvoirNature.COR, InvoiceType.FV, 1),
            // FA — avoir RRR (remise, ristourne, rabais) sans facture d'origine
            new TypedInvoiceSeed(InvoiceType.FA, 0,
                    List.of(new LineSeed(7, BigDecimal.ONE)), AvoirNature.RRR, null, -1),
            // EA — avoir de correction sur l'EV seed n°0
            new TypedInvoiceSeed(InvoiceType.EA, 3,
                    List.of(new LineSeed(3, BigDecimal.ONE)), AvoirNature.COR, InvoiceType.EV, 0)
    );

    // ══════════════════════════════════════════════════════════════
    // Point d'entrée
    // ══════════════════════════════════════════════════════════════

    @Transactional
    public void run(String... args) {
        log.info("=== Initialisation complète : Taxpayer + Profil + Users + POS + Clients + MCF + Params + Compteurs + Articles + Factures PENDING_SIGNATURE ===");

        Taxpayer taxpayer = self.initializeTaxpayer();
        if (taxpayer == null) {
            log.error("Arrêt : contribuable introuvable ou non créé.");
            return;
        }
        final UUID taxpayerId = taxpayer.getId();

        safeRun("2. Profil super admin",  () -> self.initializeSuperAdminProfile(taxpayerId));
        safeRun("3. Utilisateurs admin",  () -> self.initializeSuperAdminUsers(taxpayerId));
        safeRun("4. Points de vente",     () -> self.initializePointsOfSale(taxpayerId));
        safeRun("5. Clients",             () -> self.initializeCustomers(taxpayerId));
        safeRun("6. Config MCF",          () -> self.initializeMcfConfig(taxpayerId));
        safeRun("7. Paramètres système",  () -> self.initializeSystemParameters());
        safeRun("8. Compteurs",           () -> self.initializeCounters());
        safeRun("9. Articles",            () -> self.initializeItems(taxpayerId));
        safeRun("10. Factures seed",      () -> self.initializeSeedInvoices(taxpayerId));

        log.info("=== Initialisation complète terminée ===");
    }

    /**
     * Exécute une étape en isolant les erreurs.
     */
    private void safeRun(String label, Runnable step) {
        try {
            step.run();
        } catch (Exception e) {
            log.error("Étape {} échouée : {}", label, e.getMessage(), e);
        }
    }

    // ══════════════════════════════════════════════════════════════
    // 1. TAXPAYER
    // ══════════════════════════════════════════════════════════════

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Taxpayer initializeTaxpayer() {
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
            log.error("   ❌ Impossible de créer le taxpayer : {}", e.getMessage(), e);
            log.warn("   ⚠️ Tentative avec RCCM de secours : {}", FALLBACK_RCCM);
            taxpayer.setRccm(FALLBACK_RCCM);
            try {
                taxpayer = taxpayerRepository.saveAndFlush(taxpayer);
                log.info("   → Contribuable créé avec RCCM de secours : {}", FALLBACK_RCCM);
                return taxpayer;
            } catch (Exception ex) {
                log.error("   ❌ Échec définitif : {}", ex.getMessage(), ex);
                return null;
            }
        }
    }

    private Taxpayer fetchManagedTaxpayer(UUID taxpayerId) {
        return taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new IllegalStateException("Taxpayer introuvable : " + taxpayerId));
    }

    // ══════════════════════════════════════════════════════════════
    // 2. PROFIL SUPER_ADMIN
    // ══════════════════════════════════════════════════════════════

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Profile initializeSuperAdminProfile(UUID taxpayerId) {
        Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);
        String profileName = buildSuperAdminProfileName(taxpayer.getTradeName());
        log.info("2. Vérification du profil {} pour {}...", profileName, taxpayer.getTradeName());

        Optional<Profile> existing = profileRepository.findByNameAndTaxpayer(profileName, taxpayer);
        if (existing.isPresent()) {
            syncPermissions(existing.get());
            return existing.get();
        }

        Set<Permission> allowedPermissions = getAllowedPermissions();
        Profile superAdminProfile = Profile.builder()
                .name(profileName)
                .description("Administrateur Suprême (toutes permissions sauf gestion permissions/contribuables/licences)")
                .taxpayer(taxpayer)
                .permissions(new HashSet<>(allowedPermissions))
                .active(true)
                .build();

        superAdminProfile = profileRepository.saveAndFlush(superAdminProfile);
        log.info("   → Profil {} créé avec {} permissions ({} permissions sensibles exclues).",
                profileName, allowedPermissions.size(), EXCLUDED_PERMISSIONS.size());
        return superAdminProfile;
    }

    /**
     * Synchronise les permissions d'un profil existant avec les permissions autorisées.
     */
    private void syncPermissions(Profile profile) {
        Set<Permission> expected = getAllowedPermissions();

        Set<String> expectedNames = expected.stream()
                .map(Permission::getName)
                .collect(Collectors.toSet());

        Set<String> currentNames = profile.getPermissions().stream()
                .map(Permission::getName)
                .collect(Collectors.toSet());

        if (!currentNames.equals(expectedNames)) {
            profile.setPermissions(expected);
            profileRepository.save(profile);
            log.info("   → Permissions du profil {} synchronisées ({} perms, {} exclues).",
                    profile.getName(), expected.size(), EXCLUDED_PERMISSIONS.size());
        }
    }

    private Set<Permission> getAllowedPermissions() {
        return permissionRepository.findAll().stream()
                .filter(permission -> !EXCLUDED_PERMISSIONS.contains(permission.getName()))
                .collect(Collectors.toSet());
    }

    // ══════════════════════════════════════════════════════════════
    // 3. UTILISATEURS
    // ══════════════════════════════════════════════════════════════

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void initializeSuperAdminUsers(UUID taxpayerId) {
        log.info("3. Création des utilisateurs Super Admin...");

        Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);
        String profileName = buildSuperAdminProfileName(taxpayer.getTradeName());
        Profile superAdminProfile = profileRepository.findByNameAndTaxpayer(profileName, taxpayer)
                .orElseThrow(() -> new IllegalStateException(
                        "Profil administrateur introuvable pour le contribuable " + taxpayerId));

        for (AdminConfig admin : DEFAULT_ADMINS) {
            try {
                Optional<User> existingUser = userRepository.findByUsername(admin.username());
                if (existingUser.isPresent()) {
                    User user = existingUser.get();
                    Profile currentProfile = user.getProfile();
                    if (currentProfile == null || currentProfile.getTaxpayer() == null) {
                        user.setProfile(superAdminProfile);
                        userRepository.saveAndFlush(user);
                        log.info("   → Profil de l'utilisateur '{}' rattaché au contribuable '{}'.",
                                admin.username(), taxpayer.getTradeName());
                    } else if (!Objects.equals(currentProfile.getTaxpayer().getId(), taxpayerId)) {
                        log.warn("   ⚠️ Utilisateur '{}' déjà rattaché à un autre contribuable. "
                                        + "Aucun changement de profil effectué.",
                                admin.username());
                    } else {
                        log.debug("   → Utilisateur '{}' déjà rattaché à un profil du bon contribuable.",
                                admin.username());
                    }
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
                log.error("   ❌ Échec création user '{}' : {}", admin.username(), e.getMessage(), e);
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

    // ══════════════════════════════════════════════════════════════
    // 4. POINTS DE VENTE
    // ══════════════════════════════════════════════════════════════

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void initializePointsOfSale(UUID taxpayerId) {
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
                log.warn("   ⚠️ Échec création POS '{}' : {}", pos.getName(), e.getMessage(), e);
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

    // ══════════════════════════════════════════════════════════════
    // 5. CLIENTS
    // ══════════════════════════════════════════════════════════════

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void initializeCustomers(UUID taxpayerId) {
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
                log.warn("   ⚠️ Échec création client '{}' : {}", customer.getName(), e.getMessage(), e);
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    // 6. CONFIG MCF
    // ══════════════════════════════════════════════════════════════

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void initializeMcfConfig(UUID taxpayerId) {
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

    // ══════════════════════════════════════════════════════════════
    // 7. PARAMÈTRES SYSTÈME
    // ══════════════════════════════════════════════════════════════

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void initializeSystemParameters() {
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

    // ══════════════════════════════════════════════════════════════
    // 8. COMPTEURS
    // ══════════════════════════════════════════════════════════════

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void initializeCounters() {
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

    // ══════════════════════════════════════════════════════════════
    // 9. ARTICLES — catalogue Afrik Lonnya SA
    // ══════════════════════════════════════════════════════════════

    /**
     * Initialise le catalogue d'articles représentatif des activités
     * d'Afrik Lonnya SA :
     * <ul>
     *   <li><b>Solaire / Énergie</b> : panneaux, lampes, kits d'électrification rurale</li>
     *   <li><b>Informatique</b> : ordinateurs portables, serveurs, licences SFE</li>
     *   <li><b>Réseaux / Télécoms</b> : prestation d'installation, étude et audit</li>
     * </ul>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void initializeItems(UUID taxpayerId) {
        log.info("9. Initialisation du catalogue d'articles Afrik Lonnya...");
        Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);

        TaxGroup defaultTaxGroup = taxGroupRepository.findByLabel("B").orElse(null);
        if (defaultTaxGroup == null) {
            log.warn("   ⚠️ Groupe de taxe 'B' introuvable, étape ignorée.");
            return;
        }

        List<ItemData> items = List.of(
                // ─── Énergie solaire ───
                new ItemData("ART001", "Panneau solaire photovoltaïque 400W",
                        ItemType.LOCBIE, "pièce",
                        new BigDecimal("150000.00"), new BigDecimal("50"), "B"),
                new ItemData("ART002", "Lampe solaire LED éclairage public",
                        ItemType.LOCBIE, "pièce",
                        new BigDecimal("45000.00"), new BigDecimal("200"), "B"),
                new ItemData("ART003", "Kit d'électrification rurale solaire",
                        ItemType.LOCBIE, "kit",
                        new BigDecimal("2500000.00"), new BigDecimal("10"), "B"),

                // ─── Informatique ───
                new ItemData("ART004", "Ordinateur portable professionnel HP",
                        ItemType.LOCBIE, "pièce",
                        new BigDecimal("450000.00"), new BigDecimal("15"), "B"),
                new ItemData("ART005", "Serveur Dell PowerEdge R750",
                        ItemType.LOCBIE, "pièce",
                        new BigDecimal("3500000.00"), new BigDecimal("5"), "B"),
                new ItemData("ART006", "Licence logicielle SFE Afrik Lonnya",
                        ItemType.IMPBIE, "licence",
                        new BigDecimal("800000.00"), new BigDecimal("100"), "B"),

                // ─── Réseaux / Télécoms / Services ───
                new ItemData("ART007", "Prestation d'installation réseau (fibre/VSAT)",
                        ItemType.LOCSER, "heure",
                        new BigDecimal("25000.00"), BigDecimal.ZERO, "B"),
                new ItemData("ART008", "Étude et audit énergétique",
                        ItemType.LOCSER, "forfait",
                        new BigDecimal("1200000.00"), BigDecimal.ZERO, "B")
        );

        for (ItemData data : items) {
            try {
                createItemIfNotExists(taxpayer, defaultTaxGroup, data);
            } catch (Exception e) {
                log.warn("   ⚠️ Échec création article '{}' : {}", data.itemCode(), e.getMessage(), e);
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

        // Les services (LOCSER) ne génèrent pas de mouvement de stock
        if (data.itemType() == ItemType.LOCBIE || data.itemType() == ItemType.IMPBIE) {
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
    }

    // ══════════════════════════════════════════════════════════════
    // 10. FACTURES DE TEST
    // ══════════════════════════════════════════════════════════════

    /**
     * Initialise les factures seed PENDING_SIGNATURE.
     *
     * <p><b>Format de numérotation</b> : identique à celui produit par
     * {@code InvoiceV1Service.computeNextInvoiceNumber()} :
     * {@code {TYPE_CODE}-{ANNÉE}-{6 chiffres}} — ex. {@code FV-2026-900001}.</p>
     *
     * <p>La plage {@code 900001+} est réservée aux seeds pour ne pas entrer
     * en collision avec la séquence métier (qui démarre à {@code 000001}).</p>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void initializeSeedInvoices(UUID taxpayerId) {
        log.info("10. Initialisation de {} factures PENDING_SIGNATURE (FV + FT/EV/ET/FA/EA, format {}-{}-######)...",
                SEED_INVOICE_COUNT + SEED_TYPED_INVOICE_TEMPLATES.size(), InvoiceType.FV.getCode(),
                LocalDateTime.now().getYear());
        final Taxpayer taxpayer = fetchManagedTaxpayer(taxpayerId);
        final int currentYear = LocalDateTime.now().getYear();

        // ─── Prérequis ───
        final List<PointOfSale> pointsOfSale = pointOfSaleRepository
                .findByTaxpayerIdAndDeletedFalse(taxpayer.getId());
        final List<Customer> customers = customerRepository.findByTaxpayerId(taxpayer.getId());
        final TaxGroup taxGroup = taxGroupRepository.findByLabel("B").orElse(null);
        final WithholdingTaxGroup psvbGroup = withholdingTaxGroupRepository.findByLabel("A").orElse(null);

        // ⚠️ Tri déterministe par itemCode : indispensable pour que les indices 0..7
        //    des templates pointent toujours vers le même article, quel que soit
        //    l'ordre retourné par le SGBD.
        final List<Item> items = itemRepository.findByTaxpayerId(taxpayer.getId())
                .stream()
                .sorted(Comparator.comparing(Item::getItemCode))
                .toList();

        final int requiredItemCount = SEED_INVOICE_TEMPLATES.stream()
                .flatMap(seed -> seed.lines().stream())
                .mapToInt(LineSeed::itemIndex)
                .max()
                .orElse(0) + 1;

        if (pointsOfSale.isEmpty() || customers.isEmpty() || taxGroup == null
                || psvbGroup == null || items.size() < requiredItemCount) {
            log.warn("   ⚠️ Prérequis manquants (pos={}, clients={}, taxGroup={}, psvb={}, items={}/{}) — étape ignorée.",
                    pointsOfSale.size(), customers.size(), taxGroup != null,
                    psvbGroup != null, items.size(), requiredItemCount);
            return;
        }

        // ─── Parcours des templates ───
        for (int i = 0; i < SEED_INVOICE_TEMPLATES.size(); i++) {
            final InvoiceSeed seed = SEED_INVOICE_TEMPLATES.get(i);

            // Numérotation alignée sur InvoiceV1Service : {CODE}-{YEAR}-{6 chiffres}
            // avec plage dédiée seeds à partir de 900001.
            final String invoiceNumber = String.format("%s-%d-%06d",
                    InvoiceType.FV.getCode(),
                    currentYear,
                    SEED_INVOICE_SEQUENCE_START + i);

            if (invoiceRepository.existsByInvoiceNumberAndYear(invoiceNumber, currentYear)) {
                log.debug("   → Facture '{}' ({}) existe déjà.", invoiceNumber, currentYear);
                continue;
            }

            try {
                // ✅ Rotation sur les clients ET les PDV
                final Customer customer = customers.get(seed.customerIndex() % customers.size());
                final PointOfSale pos    = pointsOfSale.get(i % pointsOfSale.size());

                final Invoice saved = buildAndSaveSeedInvoice(
                        taxpayer, pos, customer, taxGroup, psvbGroup,
                        items, seed.lines(), invoiceNumber, currentYear,
                        InvoiceType.FV, null, null);

                log.info("   → Facture '{}' créée ({}, {} ligne(s), client='{}', PDV='{}') - HT: {} / TVA: {} / TTC: {}",
                        saved.getInvoiceNumber(), saved.getStatus(), saved.getLines().size(),
                        customer.getName(), pos.getPosCode(),
                        saved.getTotalHT(), saved.getTotalVAT(), saved.getTotalTTC());
            } catch (Exception e) {
                log.warn("   ⚠️ Échec création facture '{}' : {}", invoiceNumber, e.getMessage(), e);
            }
        }

        createTypedSeedInvoices(taxpayer, pointsOfSale, customers, taxGroup, psvbGroup, items, currentYear);
    }

    /**
     * Initialise les factures seed FT, EV, ET, FA et EA.
     *
     * <p>Chaque type a sa propre séquence ({@code 900001+}). Les avoirs référencent
     * la facture seed d'origine : elle doit donc exister, sinon la référence reste
     * sans effet et un log d'avertissement est émis.</p>
     */
    private void createTypedSeedInvoices(Taxpayer taxpayer,
                                         List<PointOfSale> pointsOfSale,
                                         List<Customer> customers,
                                         TaxGroup taxGroup,
                                         WithholdingTaxGroup psvbGroup,
                                         List<Item> items,
                                         int currentYear) {
        final Map<InvoiceType, Integer> nextSeqByType = new EnumMap<>(InvoiceType.class);

        for (int i = 0; i < SEED_TYPED_INVOICE_TEMPLATES.size(); i++) {
            final TypedInvoiceSeed seed = SEED_TYPED_INVOICE_TEMPLATES.get(i);
            final int seq = nextSeqByType.merge(seed.type(), 1, Integer::sum) - 1;
            final String invoiceNumber = buildSeedInvoiceNumber(seed.type(), seq, currentYear);

            if (invoiceRepository.existsByInvoiceNumberAndYear(invoiceNumber, currentYear)) {
                log.debug("   → Facture '{}' ({}) existe déjà.", invoiceNumber, currentYear);
                continue;
            }

            try {
                final Customer customer = customers.get(seed.customerIndex() % customers.size());
                final PointOfSale pos = pointsOfSale.get(i % pointsOfSale.size());

                final String originalInvoiceNumber;
                if (seed.avoirNature() == AvoirNature.RRR) {
                    originalInvoiceNumber = "RRR";
                } else if (seed.referenceType() != null) {
                    originalInvoiceNumber = buildSeedInvoiceNumber(seed.referenceType(), seed.referenceSeq(), currentYear);
                } else {
                    originalInvoiceNumber = null;
                }

                final Invoice saved = buildAndSaveSeedInvoice(
                        taxpayer, pos, customer, taxGroup, psvbGroup,
                        items, seed.lines(), invoiceNumber, currentYear,
                        seed.type(), seed.avoirNature(), originalInvoiceNumber);

                log.info("   → Facture '{}' créée ({}, {} ligne(s), client='{}', PDV='{}') - HT: {} / TVA: {} / TTC: {}",
                        saved.getInvoiceNumber(), saved.getStatus(), saved.getLines().size(),
                        customer.getName(), pos.getPosCode(),
                        saved.getTotalHT(), saved.getTotalVAT(), saved.getTotalTTC());
            } catch (Exception e) {
                log.warn("   ⚠️ Échec création facture '{}' : {}", invoiceNumber, e.getMessage(), e);
            }
        }
    }

    private static String buildSeedInvoiceNumber(InvoiceType type, int seq, int year) {
        return String.format("%s-%d-%06d", type.getCode(), year, SEED_INVOICE_SEQUENCE_START + seq);
    }

    /**
     * Construit et persiste une facture PENDING_SIGNATURE à partir d'un template
     * de lignes (article + quantité).
     */
    private Invoice buildAndSaveSeedInvoice(Taxpayer taxpayer,
                                            PointOfSale pos,
                                            Customer customer,
                                            TaxGroup taxGroup,
                                            WithholdingTaxGroup psvbGroup,
                                            List<Item> items,
                                            List<LineSeed> lineSeeds,
                                            String invoiceNumber,
                                            int year,
                                            InvoiceType invoiceType,
                                            AvoirNature avoirNature,
                                            String originalInvoiceNumber) {

        final Invoice invoice = Invoice.builder()
                .invoiceNumber(invoiceNumber)
                .year(year)
                .invoiceType(invoiceType)
                .avoirNature(avoirNature)
                .originalInvoiceNumber(originalInvoiceNumber)
                .duplicate(false)
                .issueDateTime(LocalDateTime.now())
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

        // ─── Construction des lignes ───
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

        // ─── Totaux par réduction ───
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

    // ══════════════════════════════════════════════════════════════
    // RECORDS
    // ══════════════════════════════════════════════════════════════

    private record AdminConfig(String username, String email, String phone, String rawPassword,
                               String firstName, String lastName) {}

    private record ItemData(String itemCode, String designation, ItemType itemType,
                            String unitOfMeasure, BigDecimal unitPriceHT,
                            BigDecimal stockQuantity, String taxGroupLabel) {}

    /** Décrit une ligne seed : index d'article dans la liste triée + quantité. */
    private record LineSeed(int itemIndex, BigDecimal quantity) {}

    /** Décrit une facture seed : client ciblé + liste de lignes. */
    private record InvoiceSeed(int customerIndex, List<LineSeed> lines) {}

    /** Facture seed d'un type autre que FV ; {@code referenceType/referenceSeq} = facture d'origine d'un avoir. */
    private record TypedInvoiceSeed(InvoiceType type, int customerIndex, List<LineSeed> lines,
                                    AvoirNature avoirNature, InvoiceType referenceType, int referenceSeq) {}
}
