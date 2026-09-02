package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ItemDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.Item;
import com.afriklonnya.sfe.dev.backend.services.v1.ItemV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.ItemSpecification;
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
@RequestMapping("/v1/items")
@RequiredArgsConstructor
@Tag(name = "Items", description = "API pour la gestion des articles/services du catalogue")
public class ItemV1Controller {

    private final ItemV1Service itemService;

    @PostMapping
    @Operation(summary = "Créer un article / service")
    @PreAuthorize("hasAuthority('SFE_ITEM_CREATE')")
    public ResponseEntity<ItemResponseDTO> createItem(@Valid @RequestBody ItemCreateDTO createDTO) {
        ItemResponseDTO response = itemService.createItem(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister tous les articles (paginé)")
    @PreAuthorize("hasAuthority('SFE_ITEM_VIEW')")
    public ResponseEntity<Page<ItemResponseDTO>> getAllItems(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort) {

        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<Item> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                ItemSpecification::build
        );
        Page<ItemResponseDTO> response = itemService.getAllItems(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un article par ID")
    @PreAuthorize("hasAuthority('SFE_ITEM_VIEW')")
    public ResponseEntity<ItemResponseDTO> getItemById(@PathVariable UUID id) {
        ItemResponseDTO response = itemService.getItemById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour un article")
    @PreAuthorize("hasAuthority('SFE_ITEM_UPDATE')")
    public ResponseEntity<ItemResponseDTO> updateItem(@Valid @RequestBody ItemUpdateDTO updateDTO) {
        ItemResponseDTO response = itemService.updateItem(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un article par ID")
    @PreAuthorize("hasAuthority('SFE_ITEM_DELETE')")
    public ResponseEntity<Void> deleteItem(@PathVariable UUID id) {
        itemService.deleteItem(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs articles par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_ITEM_BULK_DELETE')")
    public ResponseEntity<Void> deleteItemsInBulk(@RequestBody List<UUID> ids) {
        itemService.deleteItemsInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
