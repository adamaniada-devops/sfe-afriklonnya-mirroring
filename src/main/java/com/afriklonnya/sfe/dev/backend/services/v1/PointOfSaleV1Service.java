package com.afriklonnya.sfe.dev.backend.services.v1;

import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.afriklonnya.sfe.dev.backend.dtos.pointofsale.PointOfSaleCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pointofsale.PointOfSaleResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pointofsale.PointOfSaleUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.PointOfSale;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.PointOfSaleRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PointOfSaleV1Service {

    private static final String POS_NOT_FOUND_MESSAGE = "PointOfSale not found with id: ";
    private static final String TAXPAYER_NOT_FOUND_MESSAGE = "Taxpayer not found with id: ";

    private final PointOfSaleRepository pointOfSaleRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ModelMapper modelMapper;
    private final UserUtils userUtils;

    @Transactional
    public PointOfSaleResponseDTO createPointOfSale(PointOfSaleCreateDTO createDTO) {
        // 1. Récupérer l'ID du contribuable de l'utilisateur connecté
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté");
        }

        // 2. Vérifier l'existence du contribuable
        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_MESSAGE + taxpayerId));

        // 3. Mapper le DTO vers l'entité
        PointOfSale pos = modelMapper.map(createDTO, PointOfSale.class);
        pos.setTaxpayer(taxpayer);

        // 4. Si un code PDV a été fourni, vérifier l'unicité pour ce contribuable
        if (createDTO.getPosCode() != null && !createDTO.getPosCode().isBlank()) {
            if (pointOfSaleRepository.existsByPosCodeAndTaxpayerId(createDTO.getPosCode(), taxpayerId)) {
                throw new IllegalArgumentException("POS Code '" + createDTO.getPosCode() +
                        "' already exists for your taxpayer.");
            }
            pos.setPosCode(createDTO.getPosCode().toUpperCase());
        }

        // 5. La validation et la génération éventuelle du code se feront dans @PrePersist
        pos = pointOfSaleRepository.save(pos);
        return mapToResponseDTO(pos);
    }

    @Transactional(readOnly = true)
    public Page<PointOfSaleResponseDTO> getAllPointsOfSale(Specification<PointOfSale> spec, Pageable pageable) {
        Specification<PointOfSale> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return pointOfSaleRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public PointOfSaleResponseDTO getPointOfSaleById(UUID id) {
        PointOfSale pos = pointOfSaleRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(POS_NOT_FOUND_MESSAGE + id));
        return mapToResponseDTO(pos);
    }

    @Transactional
    public PointOfSaleResponseDTO updatePointOfSale(PointOfSaleUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "PointOfSaleUpdateDTO cannot be null");
        UUID posId = Objects.requireNonNull(updateDTO.getId(), "PointOfSale ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        PointOfSale existing = pointOfSaleRepository.findById(posId)
                .orElseThrow(() -> new EntityNotFoundException(POS_NOT_FOUND_MESSAGE + posId));

        // Vérification du verrou optimiste
        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                "PointOfSale with id " + posId + " has been modified by another transaction. " +
                "Current version: " + existing.getVersion() + ", sent version: " + version
            );
        }

        boolean hasChanges = false;

        // Mise à jour du code PDV avec vérification d'unicité
        if (updateDTO.getPosCode() != null && !updateDTO.getPosCode().equals(existing.getPosCode())) {
            UUID effectiveTaxpayerId = existing.getTaxpayer().getId();
            if (pointOfSaleRepository.existsByPosCodeAndTaxpayerId(updateDTO.getPosCode(), effectiveTaxpayerId)) {
                throw new IllegalArgumentException("POS Code '" + updateDTO.getPosCode() +
                        "' already exists for this taxpayer.");
            }
            existing.setPosCode(updateDTO.getPosCode().toUpperCase());
            hasChanges = true;
        }

        // Mise à jour des autres champs
        if (updateDTO.getName() != null) {
            existing.setName(updateDTO.getName());
            hasChanges = true;
        }
        if (updateDTO.getPhysicalAddress() != null) {
            existing.setPhysicalAddress(updateDTO.getPhysicalAddress());
            hasChanges = true;
        }
        if (updateDTO.getSection() != null) {
            existing.setSection(updateDTO.getSection());
            hasChanges = true;
        }
        if (updateDTO.getBlockNumber() != null) {
            existing.setBlockNumber(updateDTO.getBlockNumber());
            hasChanges = true;
        }
        if (updateDTO.getPlotNumber() != null) {
            existing.setPlotNumber(updateDTO.getPlotNumber());
            hasChanges = true;
        }
        if (updateDTO.getPhone() != null) {
            existing.setPhone(updateDTO.getPhone());
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (hasChanges) {
            // La méthode validateAndSanitize sera appelée par @PreUpdate
            existing = pointOfSaleRepository.save(existing);
        }

        return mapToResponseDTO(existing);
    }

    @Transactional
    public void deletePointOfSale(UUID id) {
        PointOfSale pos = pointOfSaleRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(POS_NOT_FOUND_MESSAGE + id));
        pos.setDeleted(true);   // isDeleted dans IdentifiableEntity
        pointOfSaleRepository.save(pos);
    }

    @Transactional
    public void deletePointsOfSaleInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            pointOfSaleRepository.softDeleteAllById(ids);
        }
    }

    private PointOfSaleResponseDTO mapToResponseDTO(PointOfSale pos) {
        PointOfSaleResponseDTO dto = modelMapper.map(pos, PointOfSaleResponseDTO.class);
        if (pos.getTaxpayer() != null) {
            dto.setTaxpayerId(pos.getTaxpayer().getId());
        }
        // Ajouter l'adresse formatée si souhaité
        dto.setFormattedCadastralAddress(pos.getFormattedCadastralAddress());
        return dto;
    }
}
