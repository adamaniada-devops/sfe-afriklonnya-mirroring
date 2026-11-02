package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.entities.ParameterTableEntry;
import com.afriklonnya.sfe.dev.backend.services.v1.ParameterTableService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Tableaux de paramétrage SFE (spec §2.35) : consultation et mise à jour des libellés et de l'activation.
 */
@RestController
@RequestMapping("/v1/parameter-tables")
@RequiredArgsConstructor
@Tag(name = "Parameter Tables", description = "Tableaux de paramétrage SFE (spec §2.35)")
public class ParameterTableV1Controller {

    private final ParameterTableService parameterTableService;

    public record ParameterEntryResponse(String tableCode, String code, String label, String mention, boolean active) {}

    public record ParameterEntryUpdate(String label, Boolean active) {}

    @GetMapping("/{tableCode}")
    @Operation(summary = "Lister les entrées d'un tableau de paramétrage")
    @PreAuthorize("hasAuthority('SFE_PARAMETER_TABLE_VIEW')")
    public ResponseEntity<List<ParameterEntryResponse>> list(@PathVariable String tableCode) {
        return ResponseEntity.ok(parameterTableService.list(tableCode).stream().map(this::toResponse).toList());
    }

    @PutMapping("/{tableCode}/{code}")
    @Operation(summary = "Mettre à jour le libellé et l'état actif d'une entrée (code officiel non modifiable)")
    @PreAuthorize("hasAuthority('SFE_PARAMETER_TABLE_UPDATE')")
    public ResponseEntity<ParameterEntryResponse> update(@PathVariable String tableCode,
                                                         @PathVariable String code,
                                                         @RequestBody ParameterEntryUpdate body) {
        ParameterTableEntry updated = parameterTableService.update(tableCode, code, body.label(), body.active());
        return ResponseEntity.ok(toResponse(updated));
    }

    private ParameterEntryResponse toResponse(ParameterTableEntry e) {
        return new ParameterEntryResponse(e.getTableCode(), e.getEntryCode(), e.getLabel(), e.getMention(), e.isActive());
    }
}
