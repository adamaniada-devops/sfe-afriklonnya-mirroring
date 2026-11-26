package com.afriklonnya.sfe.dev.backend.services.v1.pdf;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.entities.embeddables.SecurityElements;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import com.afriklonnya.sfe.dev.backend.repositories.InvoiceRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.afriklonnya.sfe.dev.backend.services.v1.TaxpayerLogoService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InvoicePdfMapperService {

        private final InvoiceRepository invoiceRepository;
        private final com.afriklonnya.sfe.dev.backend.services.InvoiceCalculationService invoiceCalculationService;
        private final TaxpayerLogoService taxpayerLogoService;

        @Transactional(readOnly = true)
        public InvoiceDataDTO buildInvoiceData(UUID invoiceId) {
                Invoice invoice = invoiceRepository.findById(invoiceId)
                        .orElseThrow(() -> new EntityNotFoundException("Facture introuvable : " + invoiceId));

                Taxpayer taxpayer = invoice.getTaxpayer();
                PointOfSale pos = invoice.getPointOfSale();

                // --- 1. Entreprise ---
                CompanyInfo company = CompanyInfo.builder()
                        .name(taxpayer.getTradeName())
                        .brandColor(taxpayer.getPdfBrandColor())
                        .pdfFooter(taxpayer.getPdfFooter())
                        .logoDataUri(taxpayerLogoService.getDataUri(taxpayer.getId()))
                        .pointVente(pos != null ? pos.getName() : "Non spécifié")
                        .ifu(taxpayer.getIfu())
                        .adresse(taxpayer.getAddress() != null ? taxpayer.getAddress() : "")
                        .operateur(invoice.getOperatorName() != null ? invoice.getOperatorName() : "")
                        .cadastre(pos != null ? pos.getFormattedCadastralAddress() : "")
                        .contact(joinNonBlank(" / ", taxpayer.getPhone(), taxpayer.getEmail()))
                        .build();

                // --- 2. Client ---
                Customer customer = invoice.getCustomer();
                ClientInfo client = ClientInfo.builder()
                        .type(customer.getCustomerType() != null ? customer.getCustomerType().name() : "-")
                        .nom(customer.getName())
                        .ifu(customer.getIfu() != null ? customer.getIfu() : "-")
                        .rccm(customer.getRccm() != null ? customer.getRccm() : "-")
                        .adresse(customer.getAddress() != null ? customer.getAddress() : "-")
                        .contact(customer.getPhone() != null ? customer.getPhone() : "-")
                        .typeClientLibelle(customer.getCustomerType() != null ? customer.getCustomerType().getDescription() : "CLIENT COMPTANT")
                        .build();

                // --- 3. Lignes de facture ---
                List<InvoiceItem> items = invoice.getLines().stream()
                        .map(line -> {
                        // Ajout du type d'article entre crochets
                        String itemTypeCode = "";
                        if (line.getItemType() != null) {
                                itemTypeCode = " [" + line.getItemType().name() + "]";
                        }
                        return InvoiceItem.builder()
                                .numero(line.getLineNumber())
                                .designation(line.getItemDesignation() + itemTypeCode
                                        // Spec §3.n : remise ou modification du prix affichée sur la ligne
                                        + (line.getDiscountAmount() != null && line.getDiscountAmount().signum() > 0
                                        ? " — remise " + line.getDiscountAmount().stripTrailingZeros().toPlainString() + " %" : "")
                                        // Spec §3.v et §6.8 : taxe spécifique affichée par article
                                        + (line.getSpecificTax() != null && line.getSpecificTax().signum() > 0
                                        ? " — taxe spécifique : " + formatAmount(line.getSpecificTax()) + " FCFA" : ""))
                                .prixUnitaire(formatAmount(line.getUnitPriceHT()) + " FCFA")
                                .quantite(line.getQuantity().intValue())
                                .quantiteLabel(formatQuantity(line.getQuantity()))
                                .montant(formatAmount(line.getLineAmountTTC()) + " FCFA")
                                .itemTypeCode(line.getItemType() != null ? line.getItemType().name() : "")
                                .build();
                        })
                        .toList();

                // --- 4. Total TTC ---
                String totalTTC = "FCFA " + formatAmount(invoice.getTotalTTC());

                // --- 5. Éléments de sécurité ---
                SecurityInfo security = null;
                if (invoice.getSecurityElements() != null) {
                SecurityElements sec = invoice.getSecurityElements();
                security = SecurityInfo.builder()
                        .codeSecef(sec.getCodeSecef())
                        .nim(sec.getIdentifiantMachine())
                        .compteurs(sec.getCompteurs())
                        .heure(sec.getDateHeureMcf() != null ?
                                sec.getDateHeureMcf().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")) : "")
                        .isf(isfOf(invoice))
                        .qrCodeUrl(sec.getQrCode())
                        .build();
                }

                // --- 6. Régime d'imposition ---
                String regime = taxpayer.getTaxRegime() != null ? taxpayer.getTaxRegime() : "Non spécifié";

                // --- 7. Comptes bancaires ---
                String comptes = taxpayer.getBankAccounts().stream()
                        .map(ba -> (ba.getBankName() != null ? ba.getBankName() : "Banque") +
                                " - " + ba.getAccountNumber())
                        .collect(Collectors.joining(", "));

                // --- 8. MENTIONS LÉGALES ---
                boolean isDuplicate = invoice.isDuplicate();
                String invoiceTypeCode = invoice.getInvoiceType().getCode();
                boolean isAvoir = invoice.getInvoiceType() == InvoiceType.FA || invoice.getInvoiceType() == InvoiceType.EA;
                String avoirNatureLabel = "";
                if (isAvoir && invoice.getAvoirNature() != null) {
                avoirNatureLabel = invoice.getAvoirNature().getLabel();
                }
                boolean isExportation = invoice.getInvoiceType() == InvoiceType.EV ||
                                        invoice.getInvoiceType() == InvoiceType.ET ||
                                        invoice.getInvoiceType() == InvoiceType.EA;
                boolean isAcompte = invoice.getInvoiceType() == InvoiceType.FT ||
                                invoice.getInvoiceType() == InvoiceType.ET;
                BigDecimal timbreQuittance = invoice.getTimbreQuittance();

                // --- PSVB (spec §6.10) : précompte calculé sur le total TTC, affiché si taux > 0 ---
                String psvbLabel = null;
                if (invoice.getPsvbGroup() != null
                        && invoice.getPsvbGroup().getTaxRate() != null
                        && invoice.getPsvbGroup().getTaxRate().signum() > 0) {
                        BigDecimal rate = invoice.getPsvbGroup().getTaxRate();
                        BigDecimal psvbAmount = invoice.getPsvbAmount() != null
                                ? invoice.getPsvbAmount()
                                : invoice.getTotalTTC().multiply(rate).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
                        psvbLabel = "PRECOMPTE PSVB (" + rate.stripTrailingZeros().toPlainString()
                                + " %) : " + formatAmount(psvbAmount) + " FCFA";
                }

                // --- Modes de paiement (spec §3.u) ---
                List<String> paymentLines = invoice.getPayments() == null ? List.of() :
                        invoice.getPayments().stream()
                                .map(p -> p.getPaymentMode() + " : " + formatAmount(p.getAmount()) + " FCFA"
                                        + (p.getReference() != null && !p.getReference().isBlank()
                                        ? " (réf. " + p.getReference() + ")" : ""))
                                .toList();

                // --- Construction du DTO complet ---
                return InvoiceDataDTO.builder()
                        .template(taxpayer.getInvoicePdfTemplate() != null
                                ? taxpayer.getInvoicePdfTemplate() : PdfTemplate.STANDARD)
                        .totalAmountInWords(invoice.getTotalAmountInWords())
                        .serviceImpots(taxpayer.getTaxOffice() != null && !taxpayer.getTaxOffice().isBlank()
                                ? taxpayer.getTaxOffice() : "non renseigné")
                        .issueDateTime(invoice.getIssueDateTime() != null
                                ? invoice.getIssueDateTime().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                                : "")
                        .psvbLabel(psvbLabel)
                        .groupSummaries(invoiceCalculationService.summarizeByGroup(invoice).stream()
                                .map(g -> InvoiceDataDTO.GroupLine.builder()
                                        .group(g.group())
                                        .rate(g.rate().stripTrailingZeros().toPlainString() + " %")
                                        .salesHT(formatAmount(g.salesHT()))
                                        .taxable(formatAmount(g.taxableBase()))
                                        .tax(formatAmount(g.taxAmount()))
                                        .build())
                                .toList())
                        .paymentLines(paymentLines)
                        .company(company)
                        .client(client)
                        .items(items)
                        .totalTTC(totalTTC)
                        .invoiceNumber(invoice.getInvoiceNumber())
                        .security(security)
                        .regimeImposition(regime)
                        .comptesBancaires(comptes)
                        .duplicate(isDuplicate)
                        .invoiceTypeCode(invoiceTypeCode)
                        .isAvoir(isAvoir)
                        .avoirNatureLabel(avoirNatureLabel)
                        .isExportation(isExportation)
                        .isAcompte(isAcompte)
                        .timbreQuittance(timbreQuittance)
                        .build();
        }

        /**
         * ISF = identifiant du SFE attribué par l'Administration (spec §1.1, §2.3).
         * Ne jamais imprimer l'IFU du contribuable à la place de l'ISF.
         */
        private String isfOf(Invoice invoice) {
                String isf = invoice.getTaxpayer() != null ? invoice.getTaxpayer().getIsf() : null;
                return isf != null && !isf.isBlank() ? isf : "non attribué";
        }

        /** Quantité avec jusqu'à 3 décimales, sans zéros inutiles (spec §6.1). */
        private String formatQuantity(BigDecimal quantity) {
                if (quantity == null) return "0";
                NumberFormat nf = NumberFormat.getNumberInstance(Locale.FRENCH);
                nf.setMinimumFractionDigits(0);
                nf.setMaximumFractionDigits(3);
                return nf.format(quantity);
        }

        private String joinNonBlank(String separator, String... values) {
                return java.util.Arrays.stream(values)
                        .filter(v -> v != null && !v.isBlank())
                        .collect(Collectors.joining(separator));
        }

        private String formatAmount(BigDecimal amount) {
                if (amount == null) return "0,00";
                NumberFormat nf = NumberFormat.getNumberInstance(Locale.FRENCH);
                nf.setMinimumFractionDigits(2);
                nf.setMaximumFractionDigits(2);
                return nf.format(amount);
        }
}
