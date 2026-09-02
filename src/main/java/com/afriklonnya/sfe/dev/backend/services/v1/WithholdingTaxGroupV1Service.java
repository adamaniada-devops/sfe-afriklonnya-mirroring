package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.withholdingtaxgroup.WithholdingTaxGroupCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.withholdingtaxgroup.WithholdingTaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.withholdingtaxgroup.WithholdingTaxGroupUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.WithholdingTaxGroup;
import com.afriklonnya.sfe.dev.backend.repositories.WithholdingTaxGroupRepository;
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
public class WithholdingTaxGroupV1Service {

    private static final String WITHHOLDING_TAX_GROUP_NOT_FOUND_MESSAGE = "WithholdingTaxGroup not found with id: ";

    private final WithholdingTaxGroupRepository withholdingTaxGroupRepository;
    private final ModelMapper modelMapper;

    @Transactional
    public WithholdingTaxGroupResponseDTO createWithholdingTaxGroup(WithholdingTaxGroupCreateDTO createDTO) {
        // Vérifier l'unicité du label
        if (withholdingTaxGroupRepository.existsByLabel(createDTO.getLabel().toUpperCase())) {
            throw new IllegalArgumentException("Label already exists: " + createDTO.getLabel());
        }

        WithholdingTaxGroup group = Objects.requireNonNull(
                modelMapper.map(createDTO, WithholdingTaxGroup.class),
                "Failed to map WithholdingTaxGroupCreateDTO to WithholdingTaxGroup entity"
        );
        // Forcer la mise en majuscule du label (comme dans l'entité)
        group.setLabel(createDTO.getLabel().toUpperCase());

        group = withholdingTaxGroupRepository.save(group);
        return modelMapper.map(group, WithholdingTaxGroupResponseDTO.class);
    }

    @Transactional(readOnly = true)
    public Page<WithholdingTaxGroupResponseDTO> getAllWithholdingTaxGroups(Specification<WithholdingTaxGroup> spec, Pageable pageable) {
        Specification<WithholdingTaxGroup> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return withholdingTaxGroupRepository.findAll(nonNullSpec, nonNullPageable)
                .map(group -> modelMapper.map(group, WithholdingTaxGroupResponseDTO.class));
    }

    @Transactional(readOnly = true)
    public WithholdingTaxGroupResponseDTO getWithholdingTaxGroupById(UUID id) {
        WithholdingTaxGroup group = withholdingTaxGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(WITHHOLDING_TAX_GROUP_NOT_FOUND_MESSAGE + id));
        return modelMapper.map(group, WithholdingTaxGroupResponseDTO.class);
    }

    @Transactional
    public WithholdingTaxGroupResponseDTO updateWithholdingTaxGroup(WithholdingTaxGroupUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "WithholdingTaxGroupUpdateDTO cannot be null");
        UUID groupId = Objects.requireNonNull(updateDTO.getId(), "WithholdingTaxGroup ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        WithholdingTaxGroup existing = withholdingTaxGroupRepository.findById(groupId)
                .orElseThrow(() -> new EntityNotFoundException(WITHHOLDING_TAX_GROUP_NOT_FOUND_MESSAGE + groupId));

        // Vérification du verrou optimiste
        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "WithholdingTaxGroup with id " + groupId + " has been modified by another transaction. " +
                            "Current version: " + existing.getVersion() + ", sent version: " + version
            );
        }

        // Vérifier l'unicité du label si modifié
        if (updateDTO.getLabel() != null) {
            String newLabel = updateDTO.getLabel().toUpperCase();
            if (!newLabel.equals(existing.getLabel()) && withholdingTaxGroupRepository.existsByLabel(newLabel)) {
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
        if (updateDTO.getTaxRate() != null) {
            if (updateDTO.getTaxRate().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Tax rate must be positive or zero");
            }
            existing.setTaxRate(updateDTO.getTaxRate());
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
            existing.validateAndSanitize();
            existing = withholdingTaxGroupRepository.save(existing);
        }

        return Objects.requireNonNull(
                modelMapper.map(existing, WithholdingTaxGroupResponseDTO.class),
                "Mapping of WithholdingTaxGroup to WithholdingTaxGroupResponseDTO returned null"
        );
    }

    @Transactional
    public void deleteWithholdingTaxGroup(UUID id) {
        WithholdingTaxGroup group = withholdingTaxGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(WITHHOLDING_TAX_GROUP_NOT_FOUND_MESSAGE + id));
        group.setDeleted(true);
        withholdingTaxGroupRepository.save(group);
    }

    @Transactional
    public void deleteWithholdingTaxGroupsInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            withholdingTaxGroupRepository.softDeleteAllById(ids);
        }
    }
}
