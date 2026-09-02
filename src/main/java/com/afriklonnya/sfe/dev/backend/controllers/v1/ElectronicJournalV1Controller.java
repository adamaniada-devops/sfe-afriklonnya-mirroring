package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.entities.ElectronicJournal;
import com.afriklonnya.sfe.dev.backend.services.v1.ElectronicJournalV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.ElectronicJournalSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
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

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/sfe/journal")
@RequiredArgsConstructor
@Tag(name = "Journal Électronique", description = "Consultation et audit du journal inaltérable (Conformité DGI)")
@SecurityRequirement(name = "bearerAuth")
public class ElectronicJournalV1Controller {

    private final ElectronicJournalV1Service journalService;

    // ---------- Consultation paginée ----------

    @GetMapping
    @Operation(summary = "Liste paginée des entrées du journal (sans snapshot complet)")
    @PreAuthorize("hasAuthority('SFE_JOURNAL_VIEW')")
    public ResponseEntity<Page<ElectronicJournalDTO.ElectronicJournalResponseDTO>> getAllJournalEntries(
            @RequestParam(required = false) String search,      // recherche dans userId, eventType, etc. ? (pas spécifié)
            @RequestParam(required = false) String[] filter,   // filtres sous forme key=value
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort
    ) {
        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);

        // Construction de la spécification (on utilise une méthode build qui accepte les filtres)
        Specification<ElectronicJournal> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                ElectronicJournalSpecification::build   // selon la signature (search, filters)
        );

        Page<ElectronicJournalDTO.ElectronicJournalResponseDTO> response =
                journalService.getAllJournalEntries(spec, pageable);
        return ResponseEntity.ok(response);
    }

    // ---------- Détail d'une entrée (avec snapshot) ----------

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer une entrée complète du journal (avec snapshot JSON)")
    @PreAuthorize("hasAuthority('SFE_JOURNAL_VIEW')")
    public ResponseEntity<ElectronicJournalDTO.ElectronicJournalDetailDTO> getJournalEntryById(
            @PathVariable UUID id
    ) {
        ElectronicJournalDTO.ElectronicJournalDetailDTO detail = journalService.getJournalEntryById(id);
        return ResponseEntity.ok(detail);
    }

    // ---------- Vérification de la chaîne de hachage ----------

    @GetMapping("/verify-chain")
    @Operation(summary = "Vérifier l'intégrité de la chaîne cryptographique du journal")
    @PreAuthorize("hasAuthority('SFE_JOURNAL_VIEW')")
    public ResponseEntity<Boolean> verifyChainIntegrity() {
        boolean isValid = journalService.verifyChainIntegrity();
        return ResponseEntity.ok(isValid);
    }

    // ---------- (Optionnel) Endpoint admin pour forcer l'écriture d'une entrée ----------

    @PostMapping("/admin/log")
    @Operation(summary = "(Admin) Écrire manuellement une entrée dans le journal (à usage exceptionnel)")
    @PreAuthorize("hasAuthority('SFE_JOURNAL_ADMIN')")
    public ResponseEntity<Void> logManualEvent(@Valid @RequestBody ElectronicJournalDTO.EventContext context) {
        journalService.logEventSync(context);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
