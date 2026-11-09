package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceDTO.InvoiceResponseDTO;
import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.entities.embeddables.SecurityElements;
import com.afriklonnya.sfe.dev.backend.enums.CounterType;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import com.afriklonnya.sfe.dev.backend.services.v1.mcf.McfCertificationService;
import com.afriklonnya.sfe.dev.backend.utils.IpUtils;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceCertifyAndDuplicateService {

        private final InvoiceRepository invoiceRepository;
        private final InvoiceV1Service invoiceV1Service;
        private final McfCertificationService mcfCertificationService;
        private final ElectronicJournalV1Service journalService;
        private final UserUtils userUtils;
        private final CounterService counterService;
        private final InvoiceApprovalService approvalService;

        // ═══════════════════════════════════════════════════════════════════════
        // CERTIFICATION via le flux SECeF BF ST 1.1
        // ═══════════════════════════════════════════════════════════════════════

        @Transactional
        public InvoiceResponseDTO certifyInvoice(UUID invoiceId) {
                Invoice invoice = findInvoiceById(invoiceId);

                if (invoice.getStatus() != InvoiceStatus.PENDING_SIGNATURE) {
                throw new IllegalStateException(
                        "Seules les factures en attente de signature (PENDING_SIGNATURE) peuvent être certifiées. "
                                + "Statut actuel : " + invoice.getStatus());
                }

                String userId = userUtils.getCurrentUserUsername();
                // ✅ IP récupérée via la source unique IpUtils
                String clientIp = IpUtils.getClientIp();

                // ─── Circuit maker / checker / certifier : contrôle AVANT tout appel MCF ───
                approvalService.assertCertifiable(invoice, userId);
                boolean separationDerogation = approvalService.isSeparationDerogation(invoice, userId);

                // ─── Opérateur = personne qui certifie (émet la facture certifiée) ───
                String certifierName = userUtils.getCurrentUserFullName();
                invoice.setOperatorName(certifierName != null && !certifierName.isBlank()
                        ? certifierName : userId);

                // ─── Certification via flux MCF (8 étapes) ───
                log.info("🚀 Démarrage certification de la facture {}", invoice.getInvoiceNumber());
                McfCertificationService.CertificationResult certif;
                try {
                certif = mcfCertificationService.certify(invoice);
                } catch (RuntimeException e) {
                log.error("❌ Échec certification MCF pour {} : {}",
                        invoice.getInvoiceNumber(), e.getMessage(), e);
                throw e;
                } catch (Exception e) {
                log.error("❌ Échec certification MCF pour {} : {}",
                        invoice.getInvoiceNumber(), e.getMessage(), e);
                throw new RuntimeException(e.getMessage(), e);
                }

                // ─── Construction des éléments de sécurité ───
                SecurityElements securityElements = SecurityElements.builder()
                        .codeSecef(certif.codeSecef())
                        .identifiantMachine(certif.identifiantMachine())
                        .compteurs(certif.compteurParType() + "/" + certif.compteurTotal()
                                + " " + certif.typeFacture())
                        .dateHeureMcf(certif.dateCertification())
                        .qrCode(buildQrCode(certif))
                        .build();

                // ─── Synchronisation compteurs SFE ───
                try {
                CounterType counterType = mapInvoiceTypeToCounterType(invoice.getInvoiceType());
                counterService.synchronizeWithMcf(
                        invoice.getTaxpayer().getId(),
                        counterType,
                        Long.parseLong(certif.compteurParType()),
                        Long.parseLong(certif.compteurTotal()));
                } catch (Exception e) {
                log.warn("Synchronisation compteurs SFE impossible : {}", e.getMessage());
                }

                // ─── Mise à jour de la facture ───
                invoice.setSecurityElements(securityElements);
                invoice.setStatus(InvoiceStatus.CERTIFIED);
                invoice.setCertifiedBy(userId);
                invoice = invoiceRepository.save(invoice);

                approvalService.onInvoiceCertified(invoice, userId);

                // ─── Journalisation ───
                journalService.logEvent(ElectronicJournalDTO.EventContext.builder()
                        .userId(userId != null ? userId : "system")
                        .eventType("CERTIFY_INVOICE")
                        .entityType("INVOICE")
                        .entityId(invoice.getId())
                        .snapshot(invoice)
                        .invoiceNumber(invoice.getInvoiceNumber())
                        .securityHash(securityElements.getCodeSecef())
                        .sourceIp(clientIp)
                        .additionalInfo("Certification MCF — Code SECeF : "
                                + securityElements.getCodeSecef())
                        .build());

                if (separationDerogation) {
                        journalService.logEvent(ElectronicJournalDTO.EventContext.builder()
                                .userId(userId != null ? userId : "system")
                                .eventType("DEROGATION_SEPARATION_TACHES")
                                .entityType("INVOICE")
                                .entityId(invoice.getId())
                                .invoiceNumber(invoice.getInvoiceNumber())
                                .sourceIp(clientIp)
                                .additionalInfo("Certification par le maker ou le checker (dérogation activée)")
                                .build());
                }

                log.info("✅ Facture {} certifiée. Code SECeF : {} — IP : {}",
                        invoice.getInvoiceNumber(), securityElements.getCodeSecef(), clientIp);

                return invoiceV1Service.mapToResponseDTO(invoice);
        }

        // ═══════════════════════════════════════════════════════════════════════
        // DUPLICATION
        // ═══════════════════════════════════════════════════════════════════════

        @Transactional
        public InvoiceResponseDTO markInvoiceAsDuplicate(UUID invoiceId) {
                Invoice invoice = findInvoiceById(invoiceId);
                String userId = userUtils.getCurrentUserUsername();
                // ✅ IP récupérée via la source unique IpUtils
                String clientIp = IpUtils.getClientIp();

                invoice.setDuplicate(true);
                invoice = invoiceRepository.save(invoice);

                journalService.logEvent(ElectronicJournalDTO.EventContext.builder()
                        .userId(userId != null ? userId : "system")
                        .eventType("DUPLICATE_INVOICE")
                        .entityType("INVOICE")
                        .entityId(invoice.getId())
                        .snapshot(invoice)
                        .invoiceNumber(invoice.getInvoiceNumber())
                        .securityHash(invoice.getSecurityElements() != null
                                ? invoice.getSecurityElements().getCodeSecef() : null)
                        .sourceIp(clientIp)
                        .additionalInfo("Facture marquée comme duplicata")
                        .build());

                return invoiceV1Service.mapToResponseDTO(invoice);
        }

        // ═══════════════════════════════════════════════════════════════════════
        // HELPERS
        // ═══════════════════════════════════════════════════════════════════════

        private Invoice findInvoiceById(UUID id) {
                return invoiceRepository.findById(id)
                        .orElseThrow(() -> new EntityNotFoundException("Invoice not found : " + id));
        }

        /**
         * QR code selon §5 du protocole : BFSECEF01;MID;SIG;IFU;DT
         */
        private String buildQrCode(McfCertificationService.CertificationResult c) {
                String dt = c.dateCertification()
                        .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
                return String.format("BFSECEF01;%s;%s;%s;%s",
                        c.identifiantMachine(), c.codeSecef(), c.ifu(), dt);
        }

        private CounterType mapInvoiceTypeToCounterType(
                com.afriklonnya.sfe.dev.backend.enums.InvoiceType invoiceType) {
                return switch (invoiceType) {
                case FV -> CounterType.FV;
                case FT -> CounterType.FT;
                case FA -> CounterType.FA;
                case EV -> CounterType.EV;
                case ET -> CounterType.ET;
                case EA -> CounterType.EA;
                };
        }
}
