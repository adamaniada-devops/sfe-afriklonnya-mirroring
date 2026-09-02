package com.afriklonnya.sfe.dev.backend.services.v1;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.dtos.mcfconfig.McfConfigCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.mcfconfig.McfConfigResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.mcfconfig.McfConfigUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.McfConfig;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.McfConfigRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class McfConfigV1Service {

    private static final String CONFIG_NOT_FOUND_MESSAGE = "McfConfig not found with id: ";
    private static final String TAXPAYER_NOT_FOUND_MESSAGE = "Taxpayer not found for current user";
    private static final String CONFIG_ALREADY_EXISTS_MESSAGE = "A configuration already exists for your taxpayer";

    private final McfConfigRepository mcfConfigRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ModelMapper modelMapper;
    private final UserUtils userUtils;

    @Transactional
    public McfConfigResponseDTO createConfig(McfConfigCreateDTO createDTO) {
        // Récupérer l'ID du contribuable de l'utilisateur connecté
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException(TAXPAYER_NOT_FOUND_MESSAGE);
        }

        // Vérifier que le contribuable existe
        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException("Taxpayer not found with id: " + taxpayerId));

        // Vérifier qu'il n'y a pas déjà une config pour ce contribuable
        if (mcfConfigRepository.findByTaxpayerId(taxpayerId).isPresent()) {
            throw new IllegalStateException(CONFIG_ALREADY_EXISTS_MESSAGE);
        }

        // Mapper et associer le contribuable
        McfConfig config = modelMapper.map(createDTO, McfConfig.class);
        config.setTaxpayer(taxpayer);

        // Validation métier selon le mode
        validateConfigByMode(config);

        config.sanitizeInput();
        config = mcfConfigRepository.save(config);
        return toResponseDTO(config);
    }

    @Transactional(readOnly = true)
    public McfConfigResponseDTO getCurrentUserConfigOrFirstLine() {
        // 1. Essayer de récupérer la config de l'utilisateur connecté
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId != null) {
            Optional<McfConfig> userConfig = mcfConfigRepository.findByTaxpayerId(taxpayerId);
            if (userConfig.isPresent()) {
                return toResponseDTO(userConfig.get());
            }
        }
        
        // 2. Sinon, récupérer la première configuration disponible (ordre arbitraire)
        McfConfig firstConfig = mcfConfigRepository.findAll(Pageable.ofSize(1))
                .stream()
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Aucune configuration MCF trouvée en base"));
        
        log.info("Aucune config pour l'utilisateur courant, utilisation de la première config trouvée (id={})", firstConfig.getId());
        return toResponseDTO(firstConfig);
    }

    @Transactional(readOnly = true)
    public Page<McfConfigResponseDTO> getAllConfigs(Specification<McfConfig> spec, Pageable pageable) {
        Specification<McfConfig> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return mcfConfigRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::toResponseDTO);
    }

    @Transactional(readOnly = true)
    public McfConfigResponseDTO getConfigById(UUID id) {
        McfConfig config = mcfConfigRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(CONFIG_NOT_FOUND_MESSAGE + id));
        return toResponseDTO(config);
    }

    @Transactional(readOnly = true)
    public McfConfigResponseDTO getConfigByTaxpayerId(UUID taxpayerId) {
        McfConfig config = mcfConfigRepository.findByTaxpayerId(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException("No McfConfig found for taxpayer id: " + taxpayerId));
        return toResponseDTO(config);
    }

    @Transactional
    public McfConfigResponseDTO updateConfig(McfConfigUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "McfConfigUpdateDTO cannot be null");
        UUID configId = Objects.requireNonNull(updateDTO.getId(), "Config ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        McfConfig existing = mcfConfigRepository.findById(configId)
                .orElseThrow(() -> new EntityNotFoundException(CONFIG_NOT_FOUND_MESSAGE + configId));

        // Vérifier que l'utilisateur connecté a le droit de modifier cette config
        // (optionnel : vérifier que le taxpayer associé correspond à celui de l'utilisateur)
        UUID currentTaxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (currentTaxpayerId != null && !existing.getTaxpayer().getId().equals(currentTaxpayerId)) {
            throw new SecurityException("You are not allowed to update this configuration");
        }

        // Vérification d'optimistic lock
        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                "McfConfig with id " + configId + " has been modified by another transaction. " +
                "Current version: " + existing.getVersion() + ", sent version: " + version
            );
        }

        boolean hasChanges = false;

        if (updateDTO.getMode() != null) {
            existing.setMode(updateDTO.getMode());
            hasChanges = true;
        }
        if (updateDTO.getSerialPortName() != null) {
            existing.setSerialPortName(updateDTO.getSerialPortName());
            hasChanges = true;
        }
        if (updateDTO.getSerialBaudRate() != null) {
            existing.setSerialBaudRate(updateDTO.getSerialBaudRate());
            hasChanges = true;
        }
        if (updateDTO.getSerialDataBits() != null) {
            existing.setSerialDataBits(updateDTO.getSerialDataBits());
            hasChanges = true;
        }
        if (updateDTO.getSerialStopBits() != null) {
            existing.setSerialStopBits(updateDTO.getSerialStopBits());
            hasChanges = true;
        }
        if (updateDTO.getSerialParity() != null) {
            existing.setSerialParity(updateDTO.getSerialParity());
            hasChanges = true;
        }
        if (updateDTO.getNetworkHost() != null) {
            existing.setNetworkHost(updateDTO.getNetworkHost());
            hasChanges = true;
        }
        if (updateDTO.getNetworkPort() != null) {
            existing.setNetworkPort(updateDTO.getNetworkPort());
            hasChanges = true;
        }
        if (updateDTO.getNetworkTimeoutMs() != null) {
            existing.setNetworkTimeoutMs(updateDTO.getNetworkTimeoutMs());
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (hasChanges) {
            validateConfigByMode(existing);
            existing.sanitizeInput();
            existing = mcfConfigRepository.save(existing);
        }

        return toResponseDTO(existing);
    }

    @Transactional
    public void deleteConfig(UUID id) {
        McfConfig config = mcfConfigRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(CONFIG_NOT_FOUND_MESSAGE + id));

        // Vérifier que l'utilisateur a le droit de supprimer
        UUID currentTaxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (currentTaxpayerId != null && !config.getTaxpayer().getId().equals(currentTaxpayerId)) {
            throw new SecurityException("You are not allowed to delete this configuration");
        }

        config.setDeleted(true);
        mcfConfigRepository.save(config);
    }

    @Transactional
    public void deleteConfigsInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            // Optionnel : vérifier que toutes les configs appartiennent au même taxpayer
            mcfConfigRepository.softDeleteAllById(ids);
        }
    }

    // Méthodes privées de validation et mapping

    private void validateConfigByMode(McfConfig config) {
        String mode = config.getMode();
        if (mode == null) return;

        if ("serial".equalsIgnoreCase(mode)) {
            if (config.getSerialPortName() == null || config.getSerialPortName().isBlank()) {
                throw new IllegalArgumentException("Mode 'serial' requires serialPortName");
            }
            if (config.getSerialBaudRate() == null) {
                throw new IllegalArgumentException("Mode 'serial' requires serialBaudRate");
            }
        } else if ("network".equalsIgnoreCase(mode)) {
            if (config.getNetworkHost() == null || config.getNetworkHost().isBlank()) {
                throw new IllegalArgumentException("Mode 'network' requires networkHost");
            }
            if (config.getNetworkPort() == null) {
                throw new IllegalArgumentException("Mode 'network' requires networkPort");
            }
        } else {
            throw new IllegalArgumentException("Invalid mode. Must be 'serial' or 'network'");
        }
    }

    private McfConfigResponseDTO toResponseDTO(McfConfig config) {
        McfConfigResponseDTO dto = modelMapper.map(config, McfConfigResponseDTO.class);
        if (config.getTaxpayer() != null) {
            dto.setTaxpayerId(config.getTaxpayer().getId());
            // Optionnel : ajouter le nom du contribuable si disponible
            // dto.setTaxpayerName(config.getTaxpayer().getName());
        }
        return dto;
    }
}
