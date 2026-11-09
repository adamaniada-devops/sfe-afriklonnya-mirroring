package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.StockMovementDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.Item;
import com.afriklonnya.sfe.dev.backend.entities.StockMovement;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.enums.StockMovementType;
import com.afriklonnya.sfe.dev.backend.repositories.ItemRepository;
import com.afriklonnya.sfe.dev.backend.repositories.StockMovementRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

/**
 * Service centralisé pour la gestion des stocks et des mouvements.
 * Combine la logique métier de mise à jour du stock et la gestion de l'historique.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StockMovementV1Service {

    private static final String MOVEMENT_NOT_FOUND = "Mouvement de stock non trouvé avec l'ID : ";
    private static final String ITEM_NOT_FOUND = "Article non trouvé avec l'ID : ";

    private final ItemRepository itemRepository;
    private final StockMovementRepository stockMovementRepository;
    private final ModelMapper modelMapper;

    // ==================== MÉTHODES DE GESTION DU STOCK ====================

    /**
     * Méthode principale pour modifier le stock d'un article.
     * Gère les validations (article physique, stock suffisant) et enregistre le mouvement.
     *
     * @param itemId       ID de l'article
     * @param delta        Variation de stock (positif = entrée, négatif = sortie)
     * @param movementType Type de mouvement (IN, OUT, RETURN, ADJUST)
     * @param reference    Référence externe (ex: numéro de facture)
     * @param note         Commentaire libre
     * @return Le StockMovement enregistré (pour traçabilité)
     * @throws IllegalStateException si le stock est insuffisant ou si l'article est un service
     */
    @Transactional
    public StockMovement updateStock(UUID itemId, BigDecimal delta, StockMovementType movementType, String reference, String note) {
        // 1. Récupération et vérification de l'article
        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new EntityNotFoundException(ITEM_NOT_FOUND + itemId));

        // 2. Vérification : seuls les biens physiques impactent le stock
        if (item.getItemType() == ItemType.LOCSER || item.getItemType() == ItemType.IMPSERV) {
            log.warn("Tentative de modification de stock sur un service (ItemType: {}). Ignoré.", item.getItemType());
            // Retourne un mouvement factice (non enregistré) car on ne fait rien
            throw new UnsupportedOperationException("Les services ne gèrent pas de stock.");
        }

        // 3. Gestion du stock null initial (safe)
        BigDecimal currentStock = item.getStockQuantity() != null ? item.getStockQuantity() : BigDecimal.ZERO;

        // 4. Calcul du nouveau stock
        BigDecimal newStock = currentStock.add(delta);

        // 5. Vérification de la règle métier : on ne peut pas avoir un stock négatif
        if (newStock.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException(
                    String.format("Stock insuffisant pour l'article '%s' (Code: %s). " +
                                    "Stock actuel : %s, Tentative de retrait : %s",
                            item.getDesignation(), item.getItemCode(), currentStock, delta.abs())
            );
        }

        // 6. Tentative de sauvegarde avec gestion du verrou optimiste
        try {
            item.setStockQuantity(newStock);
            item = itemRepository.save(item);
        } catch (OptimisticLockingFailureException e) {
            throw new IllegalStateException("Le stock a été modifié par une autre transaction. Veuillez réessayer.", e);
        }

        // 7. Enregistrement du mouvement pour traçabilité (audit)
        StockMovement movement = StockMovement.builder()
                .item(item)
                .movementType(movementType)
                .quantity(delta)
                .stockAfter(newStock)
                .reference(reference != null ? reference : "N/A")
                .note(note)
                .build();
        StockMovement savedMovement = stockMovementRepository.save(movement);

        log.info("Mouvement de stock enregistré : Article {}, Delta {}, Nouveau stock {}, Réf {}",
                item.getItemCode(), delta, newStock, reference);

        return savedMovement;
    }

    /**
     * Raccourci pour retirer du stock lors d'une vente.
     */
    @Transactional
    public StockMovement removeStock(UUID itemId, BigDecimal quantity, String invoiceNumber) {
        if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La quantité à retirer doit être positive.");
        }
        return updateStock(itemId, quantity.negate(), StockMovementType.OUT, invoiceNumber, "Vente facturée");
    }

    /**
     * Raccourci pour ajouter du stock lors d'un avoir ou d'une annulation de vente.
     */
    @Transactional
    public StockMovement addStock(UUID itemId, BigDecimal quantity, String invoiceNumber, String reason) {
        if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La quantité à ajouter doit être positive.");
        }
        return updateStock(itemId, quantity, StockMovementType.RETURN, invoiceNumber, reason);
    }

    /**
     * Raccourci pour un ajustement manuel (inventaire).
     */
    @Transactional
    public StockMovement adjustStock(UUID itemId, BigDecimal newAbsoluteQuantity, String note) {
        if (newAbsoluteQuantity.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Le stock absolu ne peut pas être négatif.");
        }
        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new EntityNotFoundException(ITEM_NOT_FOUND + itemId));

        BigDecimal currentStock = item.getStockQuantity() != null ? item.getStockQuantity() : BigDecimal.ZERO;
        BigDecimal delta = newAbsoluteQuantity.subtract(currentStock);

        return updateStock(itemId, delta, StockMovementType.ADJUST, "INVENTAIRE", note);
    }

    // ==================== CRUD DES MOUVEMENTS (HISTORIQUE) ====================

    /**
     * Crée un mouvement de stock manuel (réapprovisionnement, sortie exceptionnelle, ajustement).
     * Utilise les méthodes de gestion de stock ci-dessus.
     */
    @Transactional
    public StockMovementResponseDTO createStockMovement(StockMovementCreateDTO createDTO) {
        // 1. Récupération de l'article
        Item item = itemRepository.findById(createDTO.getItemId())
                .orElseThrow(() -> new EntityNotFoundException(ITEM_NOT_FOUND + createDTO.getItemId()));

        BigDecimal quantity = createDTO.getQuantity();
        StockMovementType type = createDTO.getMovementType();
        StockMovement movement;

        if (type == StockMovementType.ADJUST && Boolean.TRUE.equals(createDTO.getIsAbsolute())) {
            // Ajustement avec nouvelle quantité absolue
            movement = adjustStock(item.getId(), quantity, createDTO.getNote());
        } else {
            // IN / OUT / RETURN
            if (type == StockMovementType.IN || type == StockMovementType.RETURN) {
                if (quantity.compareTo(BigDecimal.ZERO) < 0) {
                    throw new IllegalArgumentException("Pour IN/RETURN, la quantité doit être positive.");
                }
                movement = updateStock(item.getId(), quantity, type, createDTO.getReference(), createDTO.getNote());
            } else if (type == StockMovementType.OUT) {
                if (quantity.compareTo(BigDecimal.ZERO) > 0) {
                    quantity = quantity.negate(); // Convertir en négatif si l'utilisateur a passé un positif
                }
                movement = updateStock(item.getId(), quantity, type, createDTO.getReference(), createDTO.getNote());
            } else {
                throw new IllegalArgumentException("Type de mouvement non supporté pour cette méthode : " + type);
            }
        }

        return mapToResponseDTO(movement);
    }

    @Transactional(readOnly = true)
    public Page<StockMovementResponseDTO> getAllStockMovements(Specification<StockMovement> spec, Pageable pageable) {
        Specification<StockMovement> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return stockMovementRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public StockMovementResponseDTO getStockMovementById(UUID id) {
        StockMovement movement = stockMovementRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(MOVEMENT_NOT_FOUND + id));
        return mapToResponseDTO(movement);
    }

    @Transactional
    public StockMovementResponseDTO updateStockMovement(StockMovementUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "UpdateDTO cannot be null");
        UUID id = Objects.requireNonNull(updateDTO.getId(), "ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        StockMovement existing = stockMovementRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(MOVEMENT_NOT_FOUND + id));

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "Mouvement modifié par une autre transaction. Version actuelle : " +
                            existing.getVersion() + ", version reçue : " + version
            );
        }

        boolean hasChanges = false;

        if (updateDTO.getNote() != null) {
            existing.setNote(updateDTO.getNote());
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (hasChanges) {
            existing = stockMovementRepository.save(existing);
        }

        return mapToResponseDTO(existing);
    }

    @Transactional
    public void deleteStockMovement(UUID id) {
        StockMovement movement = stockMovementRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(MOVEMENT_NOT_FOUND + id));
        movement.setDeleted(true);
        stockMovementRepository.save(movement);
    }

    @Transactional
    public void deleteStockMovementsInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            stockMovementRepository.softDeleteAllById(ids);
        }
    }

    // ==================== MAPPING ====================

    private StockMovementResponseDTO mapToResponseDTO(StockMovement movement) {
        StockMovementResponseDTO dto = modelMapper.map(movement, StockMovementResponseDTO.class);
        if (movement.getItem() != null) {
            dto.setItemId(movement.getItem().getId());
            dto.setItemCode(movement.getItem().getItemCode());
            dto.setItemDesignation(movement.getItem().getDesignation());
        }
        return dto;
    }
}
