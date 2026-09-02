package com.afriklonnya.sfe.dev.backend.services.v1.pdf;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.entities.embeddables.SecurityElements;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.repositories.InvoiceRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InvoicePdfMapperService {

        private final InvoiceRepository invoiceRepository;

        @Transactional(readOnly = true)
        public InvoiceDataDTO buildInvoiceData(UUID invoiceId) {
                Invoice invoice = invoiceRepository.findById(invoiceId)
                        .orElseThrow(() -> new EntityNotFoundException("Facture introuvable : " + invoiceId));

                Taxpayer taxpayer = invoice.getTaxpayer();
                PointOfSale pos = invoice.getPointOfSale();

                // --- 1. Entreprise ---
                CompanyInfo company = CompanyInfo.builder()
                        .name(taxpayer.getTradeName())
                        .pointVente(pos != null ? pos.getName() : "Non spécifié")
                        .ifu(taxpayer.getIfu())
                        .adresse(taxpayer.getAddress() != null ? taxpayer.getAddress() : "")
                        .operateur(invoice.getOperatorName() != null ? invoice.getOperatorName() : "")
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
                                .designation(line.getItemDesignation() + itemTypeCode)
                                .prixUnitaire(formatAmount(line.getUnitPriceHT()) + " FCFA")
                                .quantite(line.getQuantity().intValue())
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
                        .isf(taxpayer.getIfu() != null ? taxpayer.getIfu() : "")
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

                // --- Construction du DTO complet ---
                return InvoiceDataDTO.builder()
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

        private String formatAmount(BigDecimal amount) {
                if (amount == null) return "0,00";
                NumberFormat nf = NumberFormat.getNumberInstance(Locale.FRENCH);
                nf.setMinimumFractionDigits(2);
                nf.setMaximumFractionDigits(2);
                return nf.format(amount);
        }
}
