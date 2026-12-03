package com.afriklonnya.sfe.dev.backend.services;

import com.afriklonnya.sfe.dev.backend.entities.Invoice;
import com.afriklonnya.sfe.dev.backend.entities.InvoiceLine;
import com.afriklonnya.sfe.dev.backend.enums.PriceMode;
import com.afriklonnya.sfe.dev.backend.utils.AmountInWordsFr;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class InvoiceCalculationService {

    /**
     * Calcule tous les montants d'une facture (lignes, totaux, PSVB)
     * et arrondit conformément aux exigences 6.1 à 6.10.
     */
    public Invoice calculateInvoice(Invoice invoice) {
        if (invoice.getLines() == null || invoice.getLines().isEmpty()) {
            throw new IllegalStateException("La facture doit contenir au moins une ligne.");
        }
        if (invoice.getPriceMode() == null) {
            throw new IllegalStateException("Le mode de prix (HT ou TTC) est obligatoire.");
        }

        // 1. Calcul de chaque ligne
        for (InvoiceLine line : invoice.getLines()) {
            calculateLine(invoice.getPriceMode(), line);
        }

        // 2. Totaux calculés par groupe de taxation (exigences 6.6 et 6.7)
        Map<String, GroupTotals> groups = new LinkedHashMap<>();
        for (InvoiceLine line : invoice.getLines()) {
            groups.computeIfAbsent(groupKey(line), k -> new GroupTotals(line)).add(line);
        }

        BigDecimal totalHT  = BigDecimal.ZERO;
        BigDecimal totalTTC = BigDecimal.ZERO;
        BigDecimal totalVAT = BigDecimal.ZERO;

        for (GroupTotals group : groups.values()) {
            group.compute(invoice.getPriceMode());
            totalHT  = totalHT.add(group.htAmount);
            totalVAT = totalVAT.add(group.vatAmount);
            totalTTC = totalTTC.add(group.ttcAmount);
        }

        // Arrondi final des totaux à 2 décimales (exigence 6.2)
        invoice.setTotalHT(totalHT.setScale(2, RoundingMode.HALF_UP));
        invoice.setTotalTTC(totalTTC.setScale(2, RoundingMode.HALF_UP));
        invoice.setTotalVAT(totalVAT.setScale(2, RoundingMode.HALF_UP));
        // Spec §3.t : montant total TTC en lettres, généré côté serveur
        invoice.setTotalAmountInWords(AmountInWordsFr.toWords(invoice.getTotalTTC()));

        // 3. Calcul du timbre quittance (si règlement en espèces) – à implémenter selon les règles
        // invoice.setTimbreQuittance(...);

        // 4. Calcul du PSVB (exigence 6.10)
        calculatePSVB(invoice);

        return invoice;
    }

    /**
     * Calcule une ligne de facture en fonction du mode de prix (HT ou TTC).
     * Respecte les exigences 6.1, 6.2, 6.3, 6.5, 6.6, 6.7, 6.8, 6.9.
     */
    private void calculateLine(PriceMode priceMode, InvoiceLine line) {
        // Préparation des données avec les bonnes échelles (exigence 6.1)
        // Exigence 6.1 : quantités limitées à 3 décimales, décimales excédentaires refusées
        if (line.getQuantity().stripTrailingZeros().scale() > 3) {
            throw new IllegalStateException("Exigence 6.1 : la quantité de l'article '"
                    + line.getItemDesignation() + "' ne peut pas dépasser 3 décimales.");
        }
        BigDecimal qty = line.getQuantity().setScale(3, RoundingMode.HALF_UP);
        // Exigence 6.1 : prix unitaires limités à 2 décimales, décimales excédentaires refusées
        if (line.getUnitPriceHT().stripTrailingZeros().scale() > 2) {
            throw new IllegalStateException("Exigence 6.1 : le prix unitaire de l'article '"
                    + line.getItemDesignation() + "' ne peut pas dépasser 2 décimales.");
        }
        BigDecimal unitPrice = line.getUnitPriceHT().setScale(2, RoundingMode.HALF_UP);
        BigDecimal vatRate = line.getVatRate() != null
                ? line.getVatRate().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal discount = line.getDiscountAmount() != null ? line.getDiscountAmount() : BigDecimal.ZERO;
        BigDecimal specificTax = line.getSpecificTax() != null ? line.getSpecificTax() : BigDecimal.ZERO;

        // --- Mode HT (exigence 6.3, 6.6, 6.9) ---
        if (priceMode == PriceMode.HT) {
            // Montant HT brut = Qté × PU HT
            BigDecimal grossHT = qty.multiply(unitPrice);
            // Application de la remise sur le HT
            BigDecimal discountAmount = grossHT.multiply(discount)
                    .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
            BigDecimal lineAmountHT = grossHT.subtract(discountAmount);

            // Base TVA = HT + taxe spécifique (exigence 6.9)
            BigDecimal vatBase = lineAmountHT.add(specificTax);

            // Calcul de la TVA (exigence 6.7)
            BigDecimal vatAmount = vatBase.multiply(vatRate)
                    .divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
            // Arrondi supérieur de la TVA (exigence 6.7)
            vatAmount = vatAmount.setScale(2, RoundingMode.CEILING);

            // TTC = HT + TVA arrondie
            BigDecimal lineAmountTTC = lineAmountHT.add(vatAmount);

            // Sauvegarde avec 2 décimales (exigence 6.2)
            line.setLineAmountHT(lineAmountHT.setScale(2, RoundingMode.HALF_UP));
            line.setVatAmount(vatAmount);
            line.setLineAmountTTC(lineAmountTTC.setScale(2, RoundingMode.HALF_UP));
        }

        // --- Mode TTC (exigence 6.3, 6.6, 6.7) ---
        else { // PriceMode.TTC
            // Montant TTC brut = Qté × PU TTC
            BigDecimal grossTTC = qty.multiply(unitPrice);
            // Application de la remise sur le TTC
            BigDecimal discountAmount = grossTTC.multiply(discount)
                    .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
            // Taxe spécifique (montant total de la ligne) ajoutée au TTC : décision 2026-12-02, alignée sur le 31h MCF
            BigDecimal lineAmountTTC = grossTTC.subtract(discountAmount).add(specificTax);

            // Extraction du HT : HT = TTC / (1 + taux_TVA/100)
            BigDecimal divisor = BigDecimal.ONE.add(vatRate.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP));
            BigDecimal lineAmountHT = lineAmountTTC.divide(divisor, 6, RoundingMode.HALF_UP);

            // TVA = TTC - HT
            BigDecimal vatAmount = lineAmountTTC.subtract(lineAmountHT);
            // Arrondi supérieur de la TVA (exigence 6.7)
            vatAmount = vatAmount.setScale(2, RoundingMode.CEILING);

            // Ajustement du HT pour garantir HT + TVA = TTC (exigence 6.7)
            lineAmountHT = lineAmountTTC.subtract(vatAmount);
            lineAmountHT = lineAmountHT.setScale(2, RoundingMode.HALF_UP);

            // Sauvegarde
            line.setLineAmountHT(lineAmountHT);
            line.setVatAmount(vatAmount);
            line.setLineAmountTTC(lineAmountTTC.setScale(2, RoundingMode.HALF_UP));
        }

        // Conserver les valeurs pour affichage (exigence 6.8)
        line.setSpecificTax(specificTax.setScale(2, RoundingMode.HALF_UP));
        line.setDiscountAmount(discount.setScale(2, RoundingMode.HALF_UP));
        line.setVatRate(vatRate.setScale(2, RoundingMode.HALF_UP));
    }

    /** Synthèse d'un groupe de taxation (spec §3.o à §3.q). */
    public record GroupSummary(String group, BigDecimal rate, BigDecimal salesHT,
                               BigDecimal taxableBase, BigDecimal taxAmount) {}

    /**
     * Synthèse par groupe de taxation, calculée avec la même logique que les totaux de la facture.
     * À appeler après {@link #calculateInvoice(Invoice)}.
     */
    public List<GroupSummary> summarizeByGroup(Invoice invoice) {
        Map<String, GroupTotals> groups = new LinkedHashMap<>();
        for (InvoiceLine line : invoice.getLines()) {
            groups.computeIfAbsent(groupKey(line), k -> new GroupTotals(line)).add(line);
        }
        List<GroupSummary> summaries = new ArrayList<>();
        for (Map.Entry<String, GroupTotals> entry : groups.entrySet()) {
            GroupTotals g = entry.getValue();
            g.compute(invoice.getPriceMode());
            summaries.add(new GroupSummary(entry.getKey(), g.vatRate, g.htAmount,
                    g.htAmount.add(g.sumSpecificTax), g.vatAmount));
        }
        return summaries;
    }

    /**
     * Clé de regroupement : groupe de taxation de l'article (ex. "B"), à défaut le taux de TVA de la ligne.
     */
    private String groupKey(InvoiceLine line) {
        if (line.getItem() != null && line.getItem().getDefaultTaxGroup() != null) {
            return line.getItem().getDefaultTaxGroup().getLabel();
        }
        return "RATE-" + (line.getVatRate() != null ? line.getVatRate().toPlainString() : "0");
    }

    /**
     * Totaux d'un groupe de taxation (exigences 6.6, 6.7 et 6.9).
     * <ul>
     *   <li>Mode HT : base imposable = HT + taxe spécifique ; TVA = base × taux, arrondie à l'entier supérieur (2 déc.).</li>
     *   <li>Mode TTC : TTC du groupe ; TVA extraite = TTC × taux / (100 + taux), arrondie à l'entier supérieur.</li>
     * </ul>
     */
    private static final class GroupTotals {
        private final BigDecimal vatRate;
        private BigDecimal sumLineHT = BigDecimal.ZERO;
        private BigDecimal sumLineTTC = BigDecimal.ZERO;
        private BigDecimal sumSpecificTax = BigDecimal.ZERO;
        BigDecimal htAmount = BigDecimal.ZERO;
        BigDecimal vatAmount = BigDecimal.ZERO;
        BigDecimal ttcAmount = BigDecimal.ZERO;

        GroupTotals(InvoiceLine firstLine) {
            this.vatRate = firstLine.getVatRate() != null ? firstLine.getVatRate() : BigDecimal.ZERO;
        }

        void add(InvoiceLine line) {
            sumLineHT = sumLineHT.add(line.getLineAmountHT());
            sumLineTTC = sumLineTTC.add(line.getLineAmountTTC());
            if (line.getSpecificTax() != null) {
                sumSpecificTax = sumSpecificTax.add(line.getSpecificTax());
            }
        }

        void compute(PriceMode priceMode) {
            if (priceMode == PriceMode.HT) {
                BigDecimal taxableBase = sumLineHT.add(sumSpecificTax);
                BigDecimal tax = taxableBase.multiply(vatRate)
                        .divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP)
                        .setScale(2, RoundingMode.CEILING);
                htAmount = sumLineHT;
                vatAmount = tax;
                ttcAmount = taxableBase.add(tax);
            } else {
                // Le TTC de chaque ligne inclut déjà sa taxe spécifique (calculateLine, mode TTC) :
                // ne pas l'ajouter une seconde fois, sinon le total TTC est surévalué.
                BigDecimal ttcWithSpecific = sumLineTTC;
                BigDecimal divisor = new BigDecimal("100").add(vatRate);
                BigDecimal tax = ttcWithSpecific.multiply(vatRate)
                        .divide(divisor, 6, RoundingMode.HALF_UP)
                        .setScale(2, RoundingMode.CEILING);
                ttcAmount = ttcWithSpecific;
                vatAmount = tax;
                htAmount = sumLineTTC.subtract(tax);
            }
        }
    }

    /**
     * Exigence 6.10 : Calcul du PSVB sur le total TTC.
     */
    private void calculatePSVB(Invoice invoice) {
        if (invoice.getPsvbGroup() != null && invoice.getTotalTTC() != null) {
            BigDecimal rate = invoice.getPsvbGroup().getTaxRate(); // ex: 2.0
            BigDecimal psvbAmount = invoice.getTotalTTC()
                    .multiply(rate)
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
            invoice.setPsvbAmount(psvbAmount);
        } else {
            invoice.setPsvbAmount(BigDecimal.ZERO);
        }
    }
}
