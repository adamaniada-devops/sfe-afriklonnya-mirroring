package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.InvoiceLineDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.InvoiceLine;
import com.afriklonnya.sfe.dev.backend.services.v1.InvoiceLineV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.InvoiceLineSpecification;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/invoice-lines")
@RequiredArgsConstructor
@Tag(name = "Invoice Lines", description = "API pour la gestion des lignes de facture")
public class InvoiceLineV1Controller {

    private final InvoiceLineV1Service invoiceLineService;

    @PostMapping
    @Operation(summary = "Créer une ligne de facture")
    @PreAuthorize("hasAuthority('SFE_INVOICE_LINE_CREATE')")
    public ResponseEntity<InvoiceLineResponseDTO> createInvoiceLine(@Valid @RequestBody InvoiceLineCreateDTO createDTO) {
        InvoiceLineResponseDTO response = invoiceLineService.createInvoiceLine(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister toutes les lignes de facture (paginé)")
    @PreAuthorize("hasAuthority('SFE_INVOICE_LINE_VIEW')")
    public ResponseEntity<Page<InvoiceLineResponseDTO>> getAllInvoiceLines(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort) {

        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<InvoiceLine> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                InvoiceLineSpecification::build
        );
        Page<InvoiceLineResponseDTO> response = invoiceLineService.getAllInvoiceLines(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer une ligne de facture par ID")
    @PreAuthorize("hasAuthority('SFE_INVOICE_LINE_VIEW')")
    public ResponseEntity<InvoiceLineResponseDTO> getInvoiceLineById(@PathVariable UUID id) {
        InvoiceLineResponseDTO response = invoiceLineService.getInvoiceLineById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour une ligne de facture")
    @PreAuthorize("hasAuthority('SFE_INVOICE_LINE_UPDATE')")
    public ResponseEntity<InvoiceLineResponseDTO> updateInvoiceLine(@Valid @RequestBody InvoiceLineUpdateDTO updateDTO) {
        InvoiceLineResponseDTO response = invoiceLineService.updateInvoiceLine(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une ligne de facture par ID")
    @PreAuthorize("hasAuthority('SFE_INVOICE_LINE_DELETE')")
    public ResponseEntity<Void> deleteInvoiceLine(@PathVariable UUID id) {
        invoiceLineService.deleteInvoiceLine(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs lignes de facture par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_INVOICE_LINE_BULK_DELETE')")
    public ResponseEntity<Void> deleteInvoiceLinesInBulk(@RequestBody List<UUID> ids) {
        invoiceLineService.deleteInvoiceLinesInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
