package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.taxgroup.TaxGroupCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.taxgroup.TaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.taxgroup.TaxGroupUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.TaxGroup;
import com.afriklonnya.sfe.dev.backend.repositories.TaxGroupRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TaxGroupV1Service {

    private static final String TAX_GROUP_NOT_FOUND_MESSAGE = "TaxGroup not found with id: ";

    private final TaxGroupRepository taxGroupRepository;
    private final ModelMapper modelMapper;

    @Transactional
    public TaxGroupResponseDTO createTaxGroup(TaxGroupCreateDTO createDTO) {
        // Vérifier l'unicité du label (car logique métier)
        if (taxGroupRepository.existsByLabel(createDTO.getLabel().toUpperCase())) {
            throw new IllegalArgumentException("Label already exists: " + createDTO.getLabel());
        }

        TaxGroup taxGroup = Objects.requireNonNull(
                modelMapper.map(createDTO, TaxGroup.class),
                "Failed to map TaxGroupCreateDTO to TaxGroup entity"
        );
        // Forcer la mise en majuscule du label (comme dans l'entité)
        taxGroup.setLabel(createDTO.getLabel().toUpperCase());

        taxGroup = taxGroupRepository.save(taxGroup);
        return modelMapper.map(taxGroup, TaxGroupResponseDTO.class);
    }

    @Transactional(readOnly = true)
    public Page<TaxGroupResponseDTO> getAllTaxGroups(Specification<TaxGroup> spec, Pageable pageable) {
        Specification<TaxGroup> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return taxGroupRepository.findAll(nonNullSpec, nonNullPageable)
                .map(taxGroup -> modelMapper.map(taxGroup, TaxGroupResponseDTO.class));
    }

    @Transactional(readOnly = true)
    public TaxGroupResponseDTO getTaxGroupById(UUID id) {
        TaxGroup taxGroup = taxGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(TAX_GROUP_NOT_FOUND_MESSAGE + id));
        return modelMapper.map(taxGroup, TaxGroupResponseDTO.class);
    }

    @Transactional
    public TaxGroupResponseDTO updateTaxGroup(TaxGroupUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "TaxGroupUpdateDTO cannot be null");
        UUID taxGroupId = Objects.requireNonNull(updateDTO.getId(), "TaxGroup ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        TaxGroup existing = taxGroupRepository.findById(taxGroupId)
                .orElseThrow(() -> new EntityNotFoundException(TAX_GROUP_NOT_FOUND_MESSAGE + taxGroupId));

        // Vérification du verrou optimiste
        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "TaxGroup with id " + taxGroupId + " has been modified by another transaction. " +
                            "Current version: " + existing.getVersion() + ", sent version: " + version
            );
        }

        // Vérifier l'unicité du label si modifié
        if (updateDTO.getLabel() != null) {
            String newLabel = updateDTO.getLabel().toUpperCase();
            if (!newLabel.equals(existing.getLabel()) && taxGroupRepository.existsByLabel(newLabel)) {
                throw new IllegalArgumentException("Label already exists: " + updateDTO.getLabel());
            }
        }

        boolean hasChanges = false;

        if (updateDTO.getName() != null) {
            existing.setName(updateDTO.getName());
            hasChanges = true;
        }
        if (updateDTO.getLabel() != null) {
            existing.setLabel(updateDTO.getLabel().toUpperCase());
            hasChanges = true;
        }
        if (updateDTO.getVatRate() != null) {
            // Validation du taux positif ou zéro (déjà fait par l'annotation dans DTO, mais double contrôle)
            if (updateDTO.getVatRate().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("VAT rate must be positive or zero");
            }
            existing.setVatRate(updateDTO.getVatRate());
            hasChanges = true;
        }
        if (updateDTO.getDescription() != null) {
            existing.setDescription(updateDTO.getDescription());
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (hasChanges) {
            // Appel de la méthode de validation/nettoyage de l'entité
            existing.validateAndSanitize();
            existing = taxGroupRepository.save(existing);
        }

        return Objects.requireNonNull(
                modelMapper.map(existing, TaxGroupResponseDTO.class),
                "Mapping of TaxGroup to TaxGroupResponseDTO returned null"
        );
    }

    @Transactional
    public void deleteTaxGroup(UUID id) {
        TaxGroup taxGroup = taxGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(TAX_GROUP_NOT_FOUND_MESSAGE + id));
        taxGroup.setDeleted(true);
        taxGroupRepository.save(taxGroup);
    }

    @Transactional
    public void deleteTaxGroupsInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            taxGroupRepository.softDeleteAllById(ids);
        }
    }
}
