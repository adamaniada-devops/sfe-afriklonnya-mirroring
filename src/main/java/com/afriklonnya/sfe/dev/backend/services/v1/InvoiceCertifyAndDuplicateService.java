package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceDTO.InvoiceResponseDTO;
import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.entities.embeddables.SecurityElements;
import com.afriklonnya.sfe.dev.backend.enums.CounterType;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.repositories.*;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceCertifyAndDuplicateService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceV1Service invoiceV1Service;
    private final McfCommunicationV1Service mcfCommunicationService;
    private final ObjectMapper objectMapper;
    private final ElectronicJournalV1Service journalService;
    private final UserUtils userUtils;
    private final CounterService counterService; // NOUVEAU

    // ==================== CERTIFICATION ====================

    @Transactional
    public InvoiceResponseDTO certifyInvoice(UUID invoiceId) {
        Invoice invoice = findInvoiceById(invoiceId);

        if (invoice.getStatus() != InvoiceStatus.PENDING_SIGNATURE) {
            throw new IllegalStateException(
                "Seules les factures en attente de signature (PENDING_SIGNATURE) peuvent être certifiées. Statut actuel : " + invoice.getStatus()
            );
        }

        // Récupération de l'utilisateur courant
        String userId = userUtils.getCurrentUserUsername();
        String clientIp = userUtils.getCurrentUserIp();

        // ==================== GESTION DES COMPTEURS ====================
        // 1. Déterminer le type de compteur correspondant au type de facture
        CounterType counterType = mapInvoiceTypeToCounterType(invoice.getInvoiceType());
        
        // 2. Incrémenter les compteurs et obtenir la chaîne formatée
        String countersFormatted = counterService.incrementAndFormatCounters(
                invoice.getTaxpayer().getId(), 
                counterType
        );
        
        // 3. Récupérer le NIM du MCF (depuis la configuration ou la réponse MCF)
        // On l'obtiendra après la réponse MCF, mais on peut déjà préparer l'identifiant machine
        // L'identifiant machine sera défini par le MCF dans la réponse.
        // Pour l'instant, on conserve l'ancienne valeur ou on la laisse vide.
        // ===============================================================

        // Construction du JSON pour le MCF
        String mcfInvoiceJson = buildMcfInvoiceJson(invoice, countersFormatted);
        String mcfResponse;
        try {
            mcfResponse = mcfCommunicationService.sendInvoiceToMcf(mcfInvoiceJson);
            log.debug("Réponse MCF reçue pour la facture {} : {}", invoiceId, mcfResponse);
        } catch (Exception e) {
            log.error("Erreur lors de la certification MCF de la facture {} : {}", invoiceId, e.getMessage());
            throw new RuntimeException("Échec de la communication avec le MCF : " + e.getMessage(), e);
        }

        // Extraction des éléments de sécurité depuis la réponse MCF
        SecurityElements securityElements = extractSecurityElementsFromMcfResponse(mcfResponse);

        // ==================== SURCHARGE DES COMPTEURS ====================
        // Les spécifications exigent que le SFE fournisse les compteurs dans les éléments de sécurité.
        // On écrase donc la valeur reçue du MCF (si elle existe) par celle générée localement.
        // Le MCF peut retourner ses propres compteurs, mais le SFE doit les remplacer par les siens.
        // C'est conforme à la spécification §2.10.3.c qui définit que les compteurs sont (CPIT)/(FDOC)(ITL).
        // On met à jour le champ 'compteurs' avec notre valeur formatée.
        if (securityElements != null) {
            securityElements.setCompteurs(countersFormatted);
            // On peut aussi compléter l'identifiant machine si le MCF ne le fournit pas
            // mais on garde celui du MCF.
        } else {
            // Cas rare : la réponse MCF ne contient pas d'éléments de sécurité complets
            // On crée un SecurityElements minimal
            securityElements = SecurityElements.builder()
                    .compteurs(countersFormatted)
                    .build();
        }

        // Mise à jour de la facture
        invoice.setSecurityElements(securityElements);
        invoice.setStatus(InvoiceStatus.CERTIFIED);
        invoice = invoiceRepository.save(invoice);

        // ==================== JOURNALISATION (certification) ====================
        journalService.logEventAsync(ElectronicJournalDTO.EventContext.builder()
                .userId(userId != null ? userId : "system")
                .eventType("CERTIFY_INVOICE")
                .entityType("INVOICE")
                .entityId(invoice.getId())
                .snapshot(invoice)
                .invoiceNumber(invoice.getInvoiceNumber())
                .securityHash(securityElements != null ? securityElements.getCodeSecef() : null)
                .sourceIp(clientIp != null ? clientIp : "unknown")
                .additionalInfo("Certification réalisée via MCF - Compteurs: " + countersFormatted)
                .build());

        return invoiceV1Service.mapToResponseDTO(invoice);
    }

    // ==================== DUPLICATION ====================

    @Transactional
    public InvoiceResponseDTO markInvoiceAsDuplicate(UUID invoiceId) {
        Invoice invoice = findInvoiceById(invoiceId);

        String userId = userUtils.getCurrentUserUsername();
        String clientIp = userUtils.getCurrentUserIp();

        invoice.setDuplicate(true);
        invoice = invoiceRepository.save(invoice);

        // ==================== JOURNALISATION (duplicata) ====================
        journalService.logEventAsync(ElectronicJournalDTO.EventContext.builder()
                .userId(userId != null ? userId : "system")
                .eventType("DUPLICATE_INVOICE")
                .entityType("INVOICE")
                .entityId(invoice.getId())
                .snapshot(invoice)
                .invoiceNumber(invoice.getInvoiceNumber())
                .securityHash(invoice.getSecurityElements() != null ? invoice.getSecurityElements().getCodeSecef() : null)
                .sourceIp(clientIp != null ? clientIp : "unknown")
                .additionalInfo("Facture marquée comme duplicata")
                .build());

        return invoiceV1Service.mapToResponseDTO(invoice);
    }

    // ==================== HELPERS ====================

    private Invoice findInvoiceById(UUID id) {
        return invoiceRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Invoice not found with id: " + id));
    }

    /**
     * Mappe un InvoiceType vers un CounterType.
     */
    private CounterType mapInvoiceTypeToCounterType(com.afriklonnya.sfe.dev.backend.enums.InvoiceType invoiceType) {
        return switch (invoiceType) {
            case FV -> CounterType.FV;
            case FT -> CounterType.FT;
            case FA -> CounterType.FA;
            case EV -> CounterType.EV;
            case ET -> CounterType.ET;
            case EA -> CounterType.EA;
        };
    }

    private String buildMcfInvoiceJson(Invoice invoice, String countersFormatted) {
        ObjectNode root = objectMapper.createObjectNode();

        root.put("invoice_number", invoice.getInvoiceNumber());
        root.put("year", invoice.getYear());
        root.put("issue_date_time", invoice.getIssueDateTime().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        root.put("invoice_type", invoice.getInvoiceType().name());
        root.put("is_duplicate", invoice.isDuplicate());
        if (invoice.getOriginalInvoiceNumber() != null) {
            root.put("original_invoice_number", invoice.getOriginalInvoiceNumber());
        }

        // Ajout des compteurs formatés dans la requête (au cas où le MCF en a besoin)
        root.put("counters", countersFormatted);

        // Contribuable
        Taxpayer taxpayer = invoice.getTaxpayer();
        ObjectNode taxpayerNode = root.putObject("taxpayer");
        taxpayerNode.put("ifu", taxpayer.getIfu());
        taxpayerNode.put("trade_name", taxpayer.getTradeName());
        if (taxpayer.getRccm() != null) taxpayerNode.put("rccm", taxpayer.getRccm());
        if (taxpayer.getAddress() != null) taxpayerNode.put("address", taxpayer.getAddress());
        if (taxpayer.getPhone() != null) taxpayerNode.put("phone", taxpayer.getPhone());
        if (taxpayer.getEmail() != null) taxpayerNode.put("email", taxpayer.getEmail());

        // Point de vente
        PointOfSale pos = invoice.getPointOfSale();
        ObjectNode posNode = root.putObject("point_of_sale");
        posNode.put("pos_code", pos.getPosCode());
        posNode.put("name", pos.getName());
        if (pos.getPhysicalAddress() != null) posNode.put("physical_address", pos.getPhysicalAddress());
        if (pos.getSection() != null) posNode.put("section", pos.getSection());
        if (pos.getBlockNumber() != null) posNode.put("block_number", pos.getBlockNumber());
        if (pos.getPlotNumber() != null) posNode.put("plot_number", pos.getPlotNumber());
        if (pos.getPhone() != null) posNode.put("phone", pos.getPhone());

        // Client
        Customer customer = invoice.getCustomer();
        ObjectNode customerNode = root.putObject("customer");
        customerNode.put("ifu", customer.getIfu());
        customerNode.put("name", customer.getName());
        if (customer.getPhone() != null) customerNode.put("phone", customer.getPhone());

        // Lignes
        var linesArray = root.putArray("lines");
        for (InvoiceLine line : invoice.getLines()) {
            ObjectNode lineNode = linesArray.addObject();
            lineNode.put("item_code", line.getItemCode());
            lineNode.put("item_designation", line.getItemDesignation());
            if (line.getItemType() != null) lineNode.put("item_type", line.getItemType().name());
            lineNode.put("quantity", line.getQuantity());
            lineNode.put("unit_price_ht", line.getUnitPriceHT());
            if (line.getDiscountAmount() != null && line.getDiscountAmount().compareTo(BigDecimal.ZERO) != 0) {
                lineNode.put("discount_amount", line.getDiscountAmount());
            }
            if (line.getVatRate() != null) lineNode.put("vat_rate", line.getVatRate());
            if (line.getVatAmount() != null) lineNode.put("vat_amount", line.getVatAmount());
            if (line.getSpecificTax() != null && line.getSpecificTax().compareTo(BigDecimal.ZERO) != 0) {
                lineNode.put("specific_tax", line.getSpecificTax());
            }
            lineNode.put("line_amount_ht", line.getLineAmountHT());
            lineNode.put("line_amount_ttc", line.getLineAmountTTC());
        }

        // Totaux
        root.put("total_ht", invoice.getTotalHT());
        root.put("total_vat", invoice.getTotalVAT());
        root.put("total_ttc", invoice.getTotalTTC());
        if (invoice.getTimbreQuittance() != null) root.put("timbre_quittance", invoice.getTimbreQuittance());
        if (invoice.getTotalAmountInWords() != null) root.put("total_amount_in_words", invoice.getTotalAmountInWords());

        // Paiements
        var paymentsArray = root.putArray("payments");
        for (Payment payment : invoice.getPayments()) {
            ObjectNode payNode = paymentsArray.addObject();
            payNode.put("payment_mode", payment.getPaymentMode().name());
            payNode.put("amount", payment.getAmount());
            if (payment.getReference() != null) payNode.put("reference", payment.getReference());
            if (payment.getBank() != null) payNode.put("bank", payment.getBank());
        }

        // Commentaires
        if (invoice.getComments() != null && !invoice.getComments().isEmpty()) {
            var commentsArray = root.putArray("comments");
            for (CommentLine comment : invoice.getComments()) {
                ObjectNode comNode = commentsArray.addObject();
                comNode.put("code", comment.getCode());
                comNode.put("label", comment.getLabel());
                if (comment.getContent() != null) comNode.put("content", comment.getContent());
            }
        }

        try {
            return objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Erreur lors de la sérialisation JSON de la facture", e);
        }
    }

    private SecurityElements extractSecurityElementsFromMcfResponse(String responseJson) {
        try {
            JsonNode root = objectMapper.readTree(responseJson);
            SecurityElements elements = new SecurityElements();
            if (root.has("code_secef")) elements.setCodeSecef(root.get("code_secef").asText());
            if (root.has("qr_code")) elements.setQrCode(root.get("qr_code").asText());
            if (root.has("identifiant_machine")) elements.setIdentifiantMachine(root.get("identifiant_machine").asText());
            if (root.has("date_heure_mcf")) {
                String dateStr = root.get("date_heure_mcf").asText();
                elements.setDateHeureMcf(LocalDateTime.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            }
            // Note : les compteurs ne sont pas extraits de la réponse MCF car on les surcharge
            // avec notre valeur locale. Mais on les récupère quand même si besoin.
            if (root.has("compteurs")) {
                // On peut stocker la valeur du MCF ailleurs, mais on la remplace par la nôtre.
                // On ne fait rien ici pour ne pas écraser notre valeur.
            }
            return elements;
        } catch (Exception e) {
            log.error("Impossible de parser la réponse MCF : {}", responseJson, e);
            throw new RuntimeException("Réponse MCF invalide", e);
        }
    }
}
