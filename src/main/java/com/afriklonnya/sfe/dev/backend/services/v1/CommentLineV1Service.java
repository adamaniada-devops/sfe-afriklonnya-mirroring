package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.commentline.CommentLineCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.commentline.CommentLineResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.commentline.CommentLineUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.CommentLine;
import com.afriklonnya.sfe.dev.backend.entities.Invoice;
import com.afriklonnya.sfe.dev.backend.repositories.CommentLineRepository;
import com.afriklonnya.sfe.dev.backend.repositories.InvoiceRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CommentLineV1Service {

    private static final String COMMENT_LINE_NOT_FOUND = "CommentLine not found with id: ";
    private static final String INVOICE_NOT_FOUND = "Invoice not found with id: ";

    private final CommentLineRepository commentLineRepository;
    private final InvoiceRepository invoiceRepository;
    private final ModelMapper modelMapper;

    @Transactional
    public CommentLineResponseDTO createCommentLine(CommentLineCreateDTO createDTO) {
        CommentLine comment = modelMapper.map(createDTO, CommentLine.class);

        // Associer à une facture si fournie
        if (createDTO.getInvoiceId() != null) {
            Invoice invoice = invoiceRepository.findById(createDTO.getInvoiceId())
                    .orElseThrow(() -> new EntityNotFoundException(INVOICE_NOT_FOUND + createDTO.getInvoiceId()));
            comment.setInvoice(invoice);
        }

        comment = commentLineRepository.save(comment);
        return mapToResponseDTO(comment);
    }

    @Transactional(readOnly = true)
    public Page<CommentLineResponseDTO> getAllCommentLines(Specification<CommentLine> spec, Pageable pageable) {
        Specification<CommentLine> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return commentLineRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public CommentLineResponseDTO getCommentLineById(UUID id) {
        CommentLine comment = commentLineRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(COMMENT_LINE_NOT_FOUND + id));
        return mapToResponseDTO(comment);
    }

    @Transactional
    public CommentLineResponseDTO updateCommentLine(CommentLineUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "CommentLineUpdateDTO cannot be null");
        UUID id = Objects.requireNonNull(updateDTO.getId(), "CommentLine ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        CommentLine existing = commentLineRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(COMMENT_LINE_NOT_FOUND + id));

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "CommentLine with id " + id + " has been modified. Current version: " +
                            existing.getVersion() + ", sent version: " + version);
        }

        boolean hasChanges = false;

        if (updateDTO.getCode() != null) {
            existing.setCode(updateDTO.getCode());
            hasChanges = true;
        }
        if (updateDTO.getLabel() != null) {
            existing.setLabel(updateDTO.getLabel());
            hasChanges = true;
        }
        if (updateDTO.getContent() != null) {
            existing.setContent(updateDTO.getContent());
            hasChanges = true;
        }
        if (updateDTO.getInvoiceId() != null) {
            Invoice invoice = invoiceRepository.findById(updateDTO.getInvoiceId())
                    .orElseThrow(() -> new EntityNotFoundException(INVOICE_NOT_FOUND + updateDTO.getInvoiceId()));
            existing.setInvoice(invoice);
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (hasChanges) {
            existing = commentLineRepository.save(existing);
        }

        return mapToResponseDTO(existing);
    }

    @Transactional
    public void deleteCommentLine(UUID id) {
        CommentLine comment = commentLineRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(COMMENT_LINE_NOT_FOUND + id));
        comment.setDeleted(true);
        commentLineRepository.save(comment);
    }

    @Transactional
    public void deleteCommentLinesInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            commentLineRepository.softDeleteAllById(ids);
        }
    }

    private CommentLineResponseDTO mapToResponseDTO(CommentLine comment) {
        CommentLineResponseDTO dto = modelMapper.map(comment, CommentLineResponseDTO.class);
        if (comment.getInvoice() != null) {
            dto.setInvoiceId(comment.getInvoice().getId());
        }
        return dto;
    }
}
