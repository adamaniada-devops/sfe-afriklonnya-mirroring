package com.afriklonnya.sfe.dev.backend.services.v1.pdf.data;

import org.springframework.stereotype.Service;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO.ClientInfo;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO.CompanyInfo;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO.InvoiceItem;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO.SecurityInfo;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

@Service
public class InvoiceDataService {

        /**
         * Retourne les données d'une facture fictive pour tester l'affichage PDF.
         * Inclut toutes les mentions légales pour vérification.
         *
         * @param invoiceId identifiant de la facture (non utilisé ici)
         * @return un DTO complet avec toutes les mentions légales
         */
        public InvoiceDataDTO getInvoiceData(String invoiceId) {
                return InvoiceDataDTO.builder()
                        .company(CompanyInfo.builder()
                                .name("Afrik Lonnya SA")
                                .pointVente("Centre Ville 01")
                                .ifu("99999801D")
                                .adresse("Ouagadougou, Quartier Koulouba")
                                .operateur("1 KOUDOUGOU Rasmané")
                                .build())
                        .client(ClientInfo.builder()
                                .type("PM")
                                .nom("Société BIM SARL")
                                .ifu("00098765B")
                                .rccm("BF OUA 2023 B 5678")
                                .adresse("Ouagadougou, Zone industrielle Kossodo")
                                .contact("+226 25 40 50 60")
                                .typeClientLibelle("[PM] Personne morale")
                                .build())
                        .items(createItems())
                        .totalTTC("FCFA 2.800,00")
                        .invoiceNumber("FV-2025-000042")
                        // --- Éléments de sécurité ---
                        .security(SecurityInfo.builder()
                                .codeSecef("X3YW-ASMF-E3PT-O76T-DQRQ-YFDC")
                                .nim("EL01999914-11")
                                .compteurs("42/157 FV")   // CPIT/FDOC ITL
                                .heure("28/11/2024 13:01:31")
                                .isf("EL01999914")
                                .qrCodeUrl("https://dgi.bf/verify/X3YW-ASMF-E3PT-O76T-DQRQ-YFDC")
                                .build())
                        .regimeImposition("Régime Réel Normal")
                        .comptesBancaires("BOA - BF123456789, Ecobank - BF987654321")
                        // --- MENTIONS LÉGALES (toutes activées pour test) ---
                        .duplicate(true)                     // Affiche DUPLICATA
                        .invoiceTypeCode("FA")               // Type facture d'avoir
                        .isAvoir(true)                       // Facture d'avoir
                        .avoirNatureLabel("Correction")     // Nature de l'avoir
                        .isExportation(true)                 // Exportation
                        .isAcompte(true)                     // D'acompte
                        .timbreQuittance(new BigDecimal("500.00")) // Timbre quittance
                        .build();
        }

        private List<InvoiceItem> createItems() {
                InvoiceItem item1 = InvoiceItem.builder()
                        .numero(1)
                        .designation("MILK [A] [LOCBIE]")
                        .prixUnitaire("1.000,00")
                        .quantite(1)
                        .montant("1.000,00")
                        .itemTypeCode("LOCBIE")   // Pour affichage du type
                        .build();

                InvoiceItem item2 = InvoiceItem.builder()
                        .numero(2)
                        .designation("PAIN [B] [LOCSER]")
                        .prixUnitaire("500,00")
                        .quantite(2)
                        .montant("1.000,00")
                        .itemTypeCode("LOCSER")
                        .build();

                InvoiceItem item3 = InvoiceItem.builder()
                        .numero(3)
                        .designation("SUCRE [C] [IMPBIE]")
                        .prixUnitaire("800,00")
                        .quantite(1)
                        .montant("800,00")
                        .itemTypeCode("IMPBIE")
                        .build();

                return Arrays.asList(item1, item2, item3);
        }
}
