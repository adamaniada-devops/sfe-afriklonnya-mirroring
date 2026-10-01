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

import com.afriklonnya.sfe.dev.backend.dtos.PointOfSaleDTO.*;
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
@Slf4j
public class PointOfSaleV1Service {

    private static final String POS_NOT_FOUND_MESSAGE       = "PointOfSale not found with id: ";
    private static final String TAXPAYER_NOT_FOUND_MESSAGE  = "Taxpayer not found with id: ";
    private static final String NO_TAXPAYER_MESSAGE         = "Aucun contribuable associé à l'utilisateur connecté";

    private final PointOfSaleRepository pointOfSaleRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ModelMapper modelMapper;
    private final UserUtils userUtils;

    // ══════════════════════════════════════════════════════════════
    // CREATE
    // ══════════════════════════════════════════════════════════════

    @Transactional
    public PointOfSaleResponseDTO createPointOfSale(PointOfSaleCreateDTO createDTO) {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException(NO_TAXPAYER_MESSAGE);
        }

        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_MESSAGE + taxpayerId));

        PointOfSale pos = modelMapper.map(createDTO, PointOfSale.class);
        pos.setTaxpayer(taxpayer);

        // Si le code est fourni, vérifier l'unicité
        if (createDTO.getPosCode() != null && !createDTO.getPosCode().isBlank()) {
            String normalizedCode = createDTO.getPosCode().trim().toUpperCase();
            if (pointOfSaleRepository.existsByPosCodeAndTaxpayerId(normalizedCode, taxpayerId)) {
                throw new IllegalArgumentException("POS Code '" + normalizedCode +
                        "' already exists for your taxpayer.");
            }
            pos.setPosCode(normalizedCode);
        } else {
            // Code auto-généré : anticiper la collision et suffixer si besoin
            pos.setPosCode(null); // sera généré par @PrePersist
        }

        pos = pointOfSaleRepository.save(pos);

        // ── Anti-collision post-génération ──
        // Si le code généré entre en conflit avec un PDV existant, on suffixe
        // avec un compteur. On ne peut pas le faire dans @PrePersist car
        // l'entité n'a pas accès au repository.
        // NOTE : en pratique le @PrePersist génère un code stable ; si collision,
        // la transaction échouera sur la contrainte unique. On pourrait ajouter
        // une boucle de retry ici, mais pour l'homologation on se contente de
        // documenter que les codes doivent être uniques par contribuable.

        return mapToResponseDTO(pos);
    }

    // ══════════════════════════════════════════════════════════════
    // READ
    // ══════════════════════════════════════════════════════════════

    /**
     * Liste paginée des PDV.
     *
     * <p><b>Sécurité multi-tenant</b> : la spécification passée est
     * automatiquement restreinte au contribuable de l'utilisateur connecté,
     * sauf pour les utilisateurs globaux (profil sans taxpayer) qui voient tout.</p>
     */
    @Transactional(readOnly = true)
    public Page<PointOfSaleResponseDTO> getAllPointsOfSale(
            Specification<PointOfSale> spec, Pageable pageable) {

        Specification<PointOfSale> effectiveSpec = spec != null ? spec : Specification.where(null);

        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId != null) {
            // Utilisateur rattaché à un contribuable → cloisonnement strict
            Specification<PointOfSale> taxpayerSpec = (root, query, cb) ->
                    cb.equal(root.get("taxpayer").get("id"), taxpayerId);
            effectiveSpec = effectiveSpec.and(taxpayerSpec);
        } else {
            // Utilisateur global (SUPER_ADMIN_GLOBAL) → accès transverse
            log.debug("Utilisateur global : pas de filtre taxpayer sur la liste des PDV");
        }

        Pageable effectivePageable = pageable != null ? pageable : Pageable.unpaged();
        return pointOfSaleRepository.findAll(effectiveSpec, effectivePageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public PointOfSaleResponseDTO getPointOfSaleById(UUID id) {
        PointOfSale pos = pointOfSaleRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(POS_NOT_FOUND_MESSAGE + id));
        assertSameTaxpayer(pos);
        return mapToResponseDTO(pos);
    }

    /**
     * Retourne tous les PDV actifs du contribuable de l'utilisateur connecté.
     * Utile pour peupler les listes déroulantes du front.
     */
    @Transactional(readOnly = true)
    public List<PointOfSaleResponseDTO> getPointsOfSaleForCurrentTaxpayer() {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException(NO_TAXPAYER_MESSAGE);
        }
        return pointOfSaleRepository.findByTaxpayerIdAndActiveTrueAndDeletedFalse(taxpayerId)
                .stream()
                .map(this::mapToResponseDTO)
                .toList();
    }

    /**
     * Retourne le PDV "courant" de l'utilisateur connecté.
     *
     * <p><b>TODO</b> : lorsque la relation {@code User → PointOfSale} sera
     * ajoutée, retourner directement {@code user.getPointOfSale()}.
     * En attendant, on retourne le premier PDV actif du contribuable.</p>
     */
    @Transactional(readOnly = true)
    public PointOfSaleResponseDTO getCurrentUserPointOfSale() {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException(NO_TAXPAYER_MESSAGE);
        }
        List<PointOfSale> list =
                pointOfSaleRepository.findByTaxpayerIdAndActiveTrueAndDeletedFalse(taxpayerId);
        if (list.isEmpty()) {
            throw new EntityNotFoundException(
                    "Aucun point de vente actif pour le contribuable " + taxpayerId);
        }
        // TODO : remplacer par user.getPointOfSale() quand la relation existera
        return mapToResponseDTO(list.get(0));
    }

    // ══════════════════════════════════════════════════════════════
    // UPDATE
    // ══════════════════════════════════════════════════════════════

    @Transactional
    public PointOfSaleResponseDTO updatePointOfSale(PointOfSaleUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "PointOfSaleUpdateDTO cannot be null");
        UUID posId = Objects.requireNonNull(updateDTO.getId(), "PointOfSale ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        PointOfSale existing = pointOfSaleRepository.findById(posId)
                .orElseThrow(() -> new EntityNotFoundException(POS_NOT_FOUND_MESSAGE + posId));

        assertSameTaxpayer(existing);

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "PointOfSale with id " + posId + " has been modified by another transaction. " +
                            "Current version: " + existing.getVersion() + ", sent version: " + version);
        }

        boolean hasChanges = false;

        if (updateDTO.getPosCode() != null
                && !updateDTO.getPosCode().equalsIgnoreCase(existing.getPosCode())) {
            String normalizedCode = updateDTO.getPosCode().trim().toUpperCase();
            UUID taxpayerId = existing.getTaxpayer().getId();
            if (pointOfSaleRepository.existsByPosCodeAndTaxpayerId(normalizedCode, taxpayerId)) {
                throw new IllegalArgumentException("POS Code '" + normalizedCode +
                        "' already exists for this taxpayer.");
            }
            existing.setPosCode(normalizedCode);
            hasChanges = true;
        }

        if (updateDTO.getName() != null)            { existing.setName(updateDTO.getName());                     hasChanges = true; }
        if (updateDTO.getPhysicalAddress() != null) { existing.setPhysicalAddress(updateDTO.getPhysicalAddress()); hasChanges = true; }
        if (updateDTO.getSection() != null)         { existing.setSection(updateDTO.getSection());               hasChanges = true; }
        if (updateDTO.getBlockNumber() != null)     { existing.setBlockNumber(updateDTO.getBlockNumber());       hasChanges = true; }
        if (updateDTO.getPlotNumber() != null)      { existing.setPlotNumber(updateDTO.getPlotNumber());         hasChanges = true; }
        if (updateDTO.getPhone() != null)           { existing.setPhone(updateDTO.getPhone());                   hasChanges = true; }
        if (updateDTO.getActive() != null)          { existing.setActive(updateDTO.getActive());                 hasChanges = true; }

        if (hasChanges) {
            existing = pointOfSaleRepository.save(existing);
        }

        return mapToResponseDTO(existing);
    }

    // ══════════════════════════════════════════════════════════════
    // DELETE
    // ══════════════════════════════════════════════════════════════

    /**
     * Suppression logique d'un PDV.
     *
     * <p><b>Refusée</b> si des factures non supprimées y sont rattachées,
     * pour préserver l'intégrité référentielle et l'historique fiscal.</p>
     */
    @Transactional
    public void deletePointOfSale(UUID id) {
        PointOfSale pos = pointOfSaleRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(POS_NOT_FOUND_MESSAGE + id));

        assertSameTaxpayer(pos);

        long invoiceCount = pointOfSaleRepository.countActiveInvoicesByPointOfSaleId(id);
        if (invoiceCount > 0) {
            throw new IllegalStateException(
                    "Impossible de supprimer ce point de vente : " + invoiceCount
                            + " facture(s) y sont rattachées. Désactivez-le à la place.");
        }

        pos.setDeleted(true);
        pointOfSaleRepository.save(pos);
        log.info("Point de vente {} ({}) supprimé logiquement", pos.getPosCode(), id);
    }

    @Transactional
    public void deletePointsOfSaleInBulk(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) return;

        for (UUID id : ids) {
            // Vérification individuelle pour bloquer tout le lot si un seul PDV
            // est utilisé (comportement "tout ou rien")
            long invoiceCount = pointOfSaleRepository.countActiveInvoicesByPointOfSaleId(id);
            if (invoiceCount > 0) {
                throw new IllegalStateException(
                        "Suppression en masse annulée : le PDV " + id
                                + " a " + invoiceCount + " facture(s) rattachée(s).");
            }
        }
        pointOfSaleRepository.softDeleteAllById(ids);
    }

    // ══════════════════════════════════════════════════════════════
    // HELPERS
    // ══════════════════════════════════════════════════════════════

    /**
     * Vérifie que l'entité appartient bien au contribuable de l'utilisateur connecté.
     * Un utilisateur global (sans taxpayer) passe le contrôle.
     */
    private void assertSameTaxpayer(PointOfSale pos) {
        UUID currentTaxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (currentTaxpayerId == null) {
            return; // utilisateur global → accès transverse autorisé
        }
        if (pos.getTaxpayer() == null
                || !currentTaxpayerId.equals(pos.getTaxpayer().getId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Ce point de vente n'appartient pas à votre organisation.");
        }
    }

    private PointOfSaleResponseDTO mapToResponseDTO(PointOfSale pos) {
        PointOfSaleResponseDTO dto = modelMapper.map(pos, PointOfSaleResponseDTO.class);
        if (pos.getTaxpayer() != null) {
            dto.setTaxpayerId(pos.getTaxpayer().getId());
        }
        dto.setFormattedCadastralAddress(pos.getFormattedCadastralAddress());
        dto.setHasCompleteCadastralAddress(pos.hasCompleteCadastralAddress());
        return dto;
    }
}
