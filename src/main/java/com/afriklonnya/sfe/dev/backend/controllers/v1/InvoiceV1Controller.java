package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.InvoiceDTO.*;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO;
import com.afriklonnya.sfe.dev.backend.entities.Invoice;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.services.v1.InvoiceApprovalService;
import com.afriklonnya.sfe.dev.backend.services.v1.InvoiceCertifyAndDuplicateService;
import com.afriklonnya.sfe.dev.backend.services.v1.InvoiceV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.InvoicePdfMapperService;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.InvoicePdfService;
import com.afriklonnya.sfe.dev.backend.specifications.InvoiceSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/invoices")
@RequiredArgsConstructor
@Tag(name = "Invoices", description = "API pour la gestion des factures électroniques")
public class InvoiceV1Controller {

    private final InvoiceV1Service invoiceService;
    private final InvoiceCertifyAndDuplicateService certifyAndDuplicateService;
    private final InvoiceApprovalService approvalService;
    private final InvoicePdfMapperService invoicePdfMapperService;
    private final InvoicePdfService invoicePdfService;

    @PostMapping
    @Operation(summary = "Créer une facture avec ses lignes, paiements et commentaires")
    @PreAuthorize("hasAuthority('SFE_INVOICE_CREATE')")
    public ResponseEntity<InvoiceResponseDTO> createInvoice(@Valid @RequestBody InvoiceCreateDTO createDTO) {
        InvoiceResponseDTO response = invoiceService.createInvoice(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister toutes les factures (paginé)")
    @PreAuthorize("hasAuthority('SFE_INVOICE_VIEW')")
    public ResponseEntity<Page<InvoiceResponseDTO>> getAllInvoices(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort) {

        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<Invoice> spec = CustomPageableUtils.buildSpecification(search, filters, InvoiceSpecification::build);
        Page<InvoiceResponseDTO> response = invoiceService.getAllInvoices(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer une facture par ID")
    @PreAuthorize("hasAuthority('SFE_INVOICE_VIEW')")
    public ResponseEntity<InvoiceResponseDTO> getInvoiceById(@PathVariable UUID id) {
        InvoiceResponseDTO response = invoiceService.getInvoiceById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour une facture (remplace les lignes, paiements et commentaires)")
    @PreAuthorize("hasAuthority('SFE_INVOICE_UPDATE')")
    public ResponseEntity<InvoiceResponseDTO> updateInvoice(@Valid @RequestBody InvoiceUpdateDTO updateDTO) {
        InvoiceResponseDTO response = invoiceService.updateInvoice(updateDTO);
        return ResponseEntity.ok(response);
    }

    // ==================== NOUVEAUX ENDPOINTS ====================

    @PostMapping("/{id}/certify")
    @Operation(summary = "Certifier une facture auprès du MCF")
    @PreAuthorize("hasAuthority('SFE_INVOICE_CERTIFY')")
    public ResponseEntity<InvoiceResponseDTO> certifyInvoice(@PathVariable UUID id) {
        InvoiceResponseDTO response = certifyAndDuplicateService.certifyInvoice(id);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/certification-policy")
    @Operation(summary = "Politique de certification : dérogation à la séparation des tâches")
    @PreAuthorize("hasAuthority('SFE_INVOICE_VIEW')")
    public ResponseEntity<java.util.Map<String, Boolean>> certificationPolicy() {
        return ResponseEntity.ok(java.util.Map.of(
                "allowSelfCertification", approvalService.isSelfCertificationAllowed()));
    }

    @PutMapping("/{id}/duplicate")
    @Operation(summary = "Marquer une facture comme duplicata (passer is_duplicate à true)")
    @PreAuthorize("hasAuthority('SFE_INVOICE_UPDATE')")
    public ResponseEntity<InvoiceResponseDTO> markInvoiceAsDuplicate(@PathVariable UUID id) {
        InvoiceResponseDTO response = certifyAndDuplicateService.markInvoiceAsDuplicate(id);
        return ResponseEntity.ok(response);
    }

    // ==================== CIRCUIT MAKER / CHECKER / CERTIFIER ====================

    @PostMapping("/{id}/submit")
    @Operation(summary = "Maker : soumettre (à nouveau) une facture à la validation")
    @PreAuthorize("hasAuthority('SFE_INVOICE_CREATE')")
    public ResponseEntity<InvoiceResponseDTO> submitInvoice(@PathVariable UUID id) {
        return ResponseEntity.ok(invoiceService.mapToResponseDTO(approvalService.submit(id)));
    }

    @PostMapping("/{id}/validate")
    @Operation(summary = "Checker : valider une facture (distinct du maker) — notifie les certifiers")
    @PreAuthorize("hasAuthority('SFE_INVOICE_VALIDATE')")
    public ResponseEntity<InvoiceResponseDTO> validateInvoice(@PathVariable UUID id) {
        return ResponseEntity.ok(invoiceService.mapToResponseDTO(approvalService.validate(id)));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Checker : rejeter une facture avec un motif — renvoie au maker")
    @PreAuthorize("hasAuthority('SFE_INVOICE_VALIDATE')")
    public ResponseEntity<InvoiceResponseDTO> rejectInvoice(@PathVariable UUID id,
                                                            @Valid @RequestBody InvoiceRejectDTO body) {
        return ResponseEntity.ok(invoiceService.mapToResponseDTO(approvalService.reject(id, body.getReason())));
    }

    @GetMapping("/{id}/pdf")
    @Operation(summary = "Télécharger le PDF d’une facture certifiée ou dupliquée")
    public ResponseEntity<byte[]> downloadInvoicePdf(@PathVariable UUID id) throws Exception {
        // 1. Récupération du DTO mappé
        InvoiceDataDTO invoiceData = invoicePdfMapperService.buildInvoiceData(id);

        // 2. Vérification du statut (doit être CERTIFIED ou duplicate = true)
        Invoice invoice = invoiceService.findInvoiceById(id); // rendue publique ou utilisez une méthode existante
        if (invoice.getStatus() != InvoiceStatus.CERTIFIED && !invoice.isDuplicate()) {
            throw new IllegalStateException("La facture n'est ni certifiée ni un duplicata. Impression refusée.");
        }

        // 3. Génération du PDF
        byte[] pdfBytes = invoicePdfService.generatePdf(invoiceData);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.inline()
                .filename("facture_" + invoice.getInvoiceNumber() + ".pdf").build());

        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }
}
