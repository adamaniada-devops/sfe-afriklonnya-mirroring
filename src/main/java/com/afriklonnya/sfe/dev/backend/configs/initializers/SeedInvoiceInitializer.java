package com.afriklonnya.sfe.dev.backend.configs.initializers;

import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.enums.AvoirNature;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.PriceMode;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Factures de démonstration (seed) du contribuable Afrik Lonnya SA.
 *
 * <p>Initialisation <b>optionnelle</b> : appelée par {@link CustomDataInitializer}
 * uniquement si {@code sfe.seed.invoices.enabled=true}. Désactivée par défaut.</p>
 *
 * <p>Crée des factures au statut {@code PENDING_SIGNATURE} (FV, FT, EV, ET, FA, EA)
 * numérotées dans la plage {@code 900001+}, distincte de la séquence métier.
 * Ces factures ne sont pas des preuves de test FEC 06.</p>
 *
 * <p>Prérequis : contribuable, points de vente, clients, articles et groupes de
 * taxation doivent exister (créés par {@link TaxpayerOnboardingInitializer}).</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SeedInvoiceInitializer {

    private final TaxpayerRepository taxpayerRepository;
    private final PointOfSaleRepository pointOfSaleRepository;
    private final CustomerRepository customerRepository;
    private final TaxGroupRepository taxGroupRepository;
    private final WithholdingTaxGroupRepository withholdingTaxGroupRepository;
    private final ItemRepository itemRepository;
    private final InvoiceRepository invoiceRepository;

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
     * Modèles de factures seed (FV).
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

    /**
     * Point d'entrée. Ne fait rien si le contribuable Afrik Lonnya SA est absent
     * ou si les prérequis (PDV, clients, articles, groupes de taxation) manquent.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void run() {
        final Optional<Taxpayer> taxpayerOpt = taxpayerRepository.findByIfu(TaxpayerOnboardingInitializer.DEFAULT_IFU);
        if (taxpayerOpt.isEmpty()) {
            log.warn("Factures seed ignorées : contribuable IFU {} introuvable.",
                    TaxpayerOnboardingInitializer.DEFAULT_IFU);
            return;
        }
        final Taxpayer taxpayer = taxpayerOpt.get();
        final int currentYear = LocalDateTime.now().getYear();

        log.info("Initialisation de {} factures PENDING_SIGNATURE (FV + FT/EV/ET/FA/EA, format {}-{}-######)...",
                SEED_INVOICE_TEMPLATES.size() + SEED_TYPED_INVOICE_TEMPLATES.size(),
                InvoiceType.FV.getCode(), currentYear);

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
            log.warn("Prérequis manquants (pos={}, clients={}, taxGroup={}, psvb={}, items={}/{}) — factures seed ignorées.",
                    pointsOfSale.size(), customers.size(), taxGroup != null,
                    psvbGroup != null, items.size(), requiredItemCount);
            return;
        }

        // ─── Factures FV ───
        for (int i = 0; i < SEED_INVOICE_TEMPLATES.size(); i++) {
            final InvoiceSeed seed = SEED_INVOICE_TEMPLATES.get(i);

            // Numérotation alignée sur InvoiceV1Service : {CODE}-{YEAR}-{6 chiffres}
            // avec plage dédiée seeds à partir de 900001.
            final String invoiceNumber = String.format("%s-%d-%06d",
                    InvoiceType.FV.getCode(),
                    currentYear,
                    SEED_INVOICE_SEQUENCE_START + i);

            if (invoiceRepository.existsByInvoiceNumberAndYear(invoiceNumber, currentYear)) {
                log.debug("Facture '{}' ({}) existe déjà.", invoiceNumber, currentYear);
                continue;
            }

            try {
                // Rotation sur les clients ET les PDV
                final Customer customer = customers.get(seed.customerIndex() % customers.size());
                final PointOfSale pos = pointsOfSale.get(i % pointsOfSale.size());

                final Invoice saved = buildAndSaveSeedInvoice(
                        taxpayer, pos, customer, taxGroup, psvbGroup,
                        items, seed.lines(), invoiceNumber, currentYear,
                        InvoiceType.FV, null, null);

                log.info("Facture '{}' créée ({}, {} ligne(s), client='{}', PDV='{}') - HT: {} / TVA: {} / TTC: {}",
                        saved.getInvoiceNumber(), saved.getStatus(), saved.getLines().size(),
                        customer.getName(), pos.getPosCode(),
                        saved.getTotalHT(), saved.getTotalVAT(), saved.getTotalTTC());
            } catch (Exception e) {
                log.warn("Échec création facture '{}' : {}", invoiceNumber, e.getMessage(), e);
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
                log.debug("Facture '{}' ({}) existe déjà.", invoiceNumber, currentYear);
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

                log.info("Facture '{}' créée ({}, {} ligne(s), client='{}', PDV='{}') - HT: {} / TVA: {} / TTC: {}",
                        saved.getInvoiceNumber(), saved.getStatus(), saved.getLines().size(),
                        customer.getName(), pos.getPosCode(),
                        saved.getTotalHT(), saved.getTotalVAT(), saved.getTotalTTC());
            } catch (Exception e) {
                log.warn("Échec création facture '{}' : {}", invoiceNumber, e.getMessage(), e);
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

    /** Décrit une ligne seed : index d'article dans la liste triée + quantité. */
    private record LineSeed(int itemIndex, BigDecimal quantity) {}

    /** Décrit une facture seed : client ciblé + liste de lignes. */
    private record InvoiceSeed(int customerIndex, List<LineSeed> lines) {}

    /** Facture seed d'un type autre que FV ; {@code referenceType/referenceSeq} = facture d'origine d'un avoir. */
    private record TypedInvoiceSeed(InvoiceType type, int customerIndex, List<LineSeed> lines,
                                    AvoirNature avoirNature, InvoiceType referenceType, int referenceSeq) {}
}
