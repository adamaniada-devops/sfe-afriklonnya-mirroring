package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.commentline.CommentLineCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.commentline.CommentLineResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.commentline.CommentLineUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.CommentLine;
import com.afriklonnya.sfe.dev.backend.services.v1.CommentLineV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.CommentLineSpecification;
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
@RequestMapping("/v1/comment-lines")
@RequiredArgsConstructor
@Tag(name = "Comment Lines", description = "API pour la gestion des lignes de commentaire")
public class CommentLineV1Controller {

    private final CommentLineV1Service commentLineService;

    @PostMapping
    @Operation(summary = "Créer une ligne de commentaire")
    @PreAuthorize("hasAuthority('SFE_COMMENT_LINE_CREATE')")
    public ResponseEntity<CommentLineResponseDTO> createCommentLine(@Valid @RequestBody CommentLineCreateDTO createDTO) {
        CommentLineResponseDTO response = commentLineService.createCommentLine(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister toutes les lignes de commentaire (paginé)")
    @PreAuthorize("hasAuthority('SFE_COMMENT_LINE_VIEW')")
    public ResponseEntity<Page<CommentLineResponseDTO>> getAllCommentLines(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort) {

        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<CommentLine> spec = CustomPageableUtils.buildSpecification(search, filters, CommentLineSpecification::build);
        Page<CommentLineResponseDTO> response = commentLineService.getAllCommentLines(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer une ligne de commentaire par ID")
    @PreAuthorize("hasAuthority('SFE_COMMENT_LINE_VIEW')")
    public ResponseEntity<CommentLineResponseDTO> getCommentLineById(@PathVariable UUID id) {
        CommentLineResponseDTO response = commentLineService.getCommentLineById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour une ligne de commentaire")
    @PreAuthorize("hasAuthority('SFE_COMMENT_LINE_UPDATE')")
    public ResponseEntity<CommentLineResponseDTO> updateCommentLine(@Valid @RequestBody CommentLineUpdateDTO updateDTO) {
        CommentLineResponseDTO response = commentLineService.updateCommentLine(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une ligne de commentaire par ID")
    @PreAuthorize("hasAuthority('SFE_COMMENT_LINE_DELETE')")
    public ResponseEntity<Void> deleteCommentLine(@PathVariable UUID id) {
        commentLineService.deleteCommentLine(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs lignes de commentaire par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_COMMENT_LINE_BULK_DELETE')")
    public ResponseEntity<Void> deleteCommentLinesInBulk(@RequestBody List<UUID> ids) {
        commentLineService.deleteCommentLinesInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
