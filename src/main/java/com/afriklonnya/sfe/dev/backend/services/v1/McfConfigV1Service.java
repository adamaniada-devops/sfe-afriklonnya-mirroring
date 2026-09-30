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
    private static final String CURRENT_USER_CONFIG_NOT_FOUND_MESSAGE =
            "No McfConfig found for current user's taxpayer";

    private final McfConfigRepository mcfConfigRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ModelMapper modelMapper;
    private final UserUtils userUtils;

    // ---------------------------------------------------------------------
    // CREATE
    // ---------------------------------------------------------------------

    @Transactional
    public McfConfigResponseDTO createConfig(McfConfigCreateDTO createDTO) {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException(TAXPAYER_NOT_FOUND_MESSAGE);
        }

        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException("Taxpayer not found with id: " + taxpayerId));

        if (mcfConfigRepository.findByTaxpayerId(taxpayerId).isPresent()) {
            throw new IllegalStateException(CONFIG_ALREADY_EXISTS_MESSAGE);
        }

        McfConfig config = modelMapper.map(createDTO, McfConfig.class);
        config.setTaxpayer(taxpayer);

        validateConfigByMode(config);
        config.sanitizeInput();
        config = mcfConfigRepository.save(config);
        return toResponseDTO(config);
    }

    // ---------------------------------------------------------------------
    // CREATE OR UPDATE (upsert) — par taxpayer de l'utilisateur connecté
    // ---------------------------------------------------------------------

    /**
     * Crée la configuration MCF du taxpayer de l'utilisateur connecté si elle n'existe pas,
     * ou la met à jour sinon. Une seule config par taxpayer (contrainte unique en base).
     *
     * @param dto les champs de la configuration (mode, params série/réseau, active)
     * @return la configuration créée ou mise à jour
     */
    @Transactional
    public McfConfigResponseDTO createOrUpdateCurrentUserConfig(McfConfigCreateDTO dto) {
        Objects.requireNonNull(dto, "McfConfigCreateDTO cannot be null");

        // 1. Récupérer le taxpayer de l'utilisateur connecté
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException(TAXPAYER_NOT_FOUND_MESSAGE);
        }

        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException("Taxpayer not found with id: " + taxpayerId));

        // 2. Chercher une config existante pour ce taxpayer
        Optional<McfConfig> existingOpt = mcfConfigRepository.findByTaxpayerId(taxpayerId);

        McfConfig config;
        boolean isNew;

        if (existingOpt.isPresent()) {
            // ---------- UPDATE ----------
            config = existingOpt.get();
            isNew = false;

            config.setMode(dto.getMode());
            config.setSerialPortName(dto.getSerialPortName());
            config.setSerialBaudRate(dto.getSerialBaudRate());
            config.setSerialDataBits(dto.getSerialDataBits());
            config.setSerialStopBits(dto.getSerialStopBits());
            config.setSerialParity(dto.getSerialParity());
            config.setNetworkHost(dto.getNetworkHost());
            config.setNetworkPort(dto.getNetworkPort());
            config.setNetworkTimeoutMs(dto.getNetworkTimeoutMs());

            // `active` est optionnel : on ne l'écrase que s'il est fourni (commenté parce que non fourni coté DTO)
            // if (dto.getActive() != null) {
            //     config.setActive(dto.getActive());
            // }
        } else {
            // ---------- CREATE ----------
            config = modelMapper.map(dto, McfConfig.class);
            config.setTaxpayer(taxpayer);
            isNew = true;
        }

        // 3. Valider selon le mode, assainir et persister
        validateConfigByMode(config);
        config.sanitizeInput();
        config = mcfConfigRepository.save(config);

        log.info("McfConfig {} pour taxpayerId={} (id={})",
                isNew ? "créée" : "mise à jour",
                taxpayerId, config.getId());

        return toResponseDTO(config);
    }

    // ---------------------------------------------------------------------
    // READ
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public McfConfigResponseDTO getCurrentUserConfigOrFirstLine() {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId != null) {
            Optional<McfConfig> userConfig = mcfConfigRepository.findByTaxpayerId(taxpayerId);
            if (userConfig.isPresent()) {
                return toResponseDTO(userConfig.get());
            }
        }

        McfConfig firstConfig = mcfConfigRepository.findAll(Pageable.ofSize(1))
                .stream()
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Aucune configuration MCF trouvée en base"));

        log.info("Aucune config pour l'utilisateur courant, utilisation de la première config trouvée (id={})",
                firstConfig.getId());
        return toResponseDTO(firstConfig);
    }

    @Transactional(readOnly = true)
    public McfConfigResponseDTO getCurrentUserConfig() {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException(TAXPAYER_NOT_FOUND_MESSAGE);
        }

        McfConfig config = mcfConfigRepository.findByTaxpayerId(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException(CURRENT_USER_CONFIG_NOT_FOUND_MESSAGE));

        log.debug("Configuration MCF courante récupérée pour taxpayerId={}", taxpayerId);
        return toResponseDTO(config);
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

    // ---------------------------------------------------------------------
    // UPDATE (par ID + optimistic lock)
    // ---------------------------------------------------------------------

    @Transactional
    public McfConfigResponseDTO updateConfig(McfConfigUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "McfConfigUpdateDTO cannot be null");
        UUID configId = Objects.requireNonNull(updateDTO.getId(), "Config ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        McfConfig existing = mcfConfigRepository.findById(configId)
                .orElseThrow(() -> new EntityNotFoundException(CONFIG_NOT_FOUND_MESSAGE + configId));

        UUID currentTaxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (currentTaxpayerId != null && !existing.getTaxpayer().getId().equals(currentTaxpayerId)) {
            throw new SecurityException("You are not allowed to update this configuration");
        }

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                "McfConfig with id " + configId + " has been modified by another transaction. " +
                "Current version: " + existing.getVersion() + ", sent version: " + version
            );
        }

        boolean hasChanges = false;

        if (updateDTO.getMode() != null) { existing.setMode(updateDTO.getMode()); hasChanges = true; }
        if (updateDTO.getSerialPortName() != null) { existing.setSerialPortName(updateDTO.getSerialPortName()); hasChanges = true; }
        if (updateDTO.getSerialBaudRate() != null) { existing.setSerialBaudRate(updateDTO.getSerialBaudRate()); hasChanges = true; }
        if (updateDTO.getSerialDataBits() != null) { existing.setSerialDataBits(updateDTO.getSerialDataBits()); hasChanges = true; }
        if (updateDTO.getSerialStopBits() != null) { existing.setSerialStopBits(updateDTO.getSerialStopBits()); hasChanges = true; }
        if (updateDTO.getSerialParity() != null) { existing.setSerialParity(updateDTO.getSerialParity()); hasChanges = true; }
        if (updateDTO.getNetworkHost() != null) { existing.setNetworkHost(updateDTO.getNetworkHost()); hasChanges = true; }
        if (updateDTO.getNetworkPort() != null) { existing.setNetworkPort(updateDTO.getNetworkPort()); hasChanges = true; }
        if (updateDTO.getNetworkTimeoutMs() != null) { existing.setNetworkTimeoutMs(updateDTO.getNetworkTimeoutMs()); hasChanges = true; }
        if (updateDTO.getActive() != null) { existing.setActive(updateDTO.getActive()); hasChanges = true; }

        if (hasChanges) {
            validateConfigByMode(existing);
            existing.sanitizeInput();
            existing = mcfConfigRepository.save(existing);
        }

        return toResponseDTO(existing);
    }

    // ---------------------------------------------------------------------
    // DELETE
    // ---------------------------------------------------------------------

    @Transactional
    public void deleteConfig(UUID id) {
        McfConfig config = mcfConfigRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(CONFIG_NOT_FOUND_MESSAGE + id));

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
            mcfConfigRepository.softDeleteAllById(ids);
        }
    }

    // ---------------------------------------------------------------------
    // Méthodes privées
    // ---------------------------------------------------------------------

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
        }
        return dto;
    }
}
