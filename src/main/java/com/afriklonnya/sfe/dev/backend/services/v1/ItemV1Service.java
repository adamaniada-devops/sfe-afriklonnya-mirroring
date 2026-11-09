package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ItemDTO.*;
import com.afriklonnya.sfe.dev.backend.dtos.TaxGroupDTO.TaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.entities.Item;
import com.afriklonnya.sfe.dev.backend.entities.TaxGroup;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.enums.StockMovementType;
import com.afriklonnya.sfe.dev.backend.repositories.ItemRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxGroupRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class ItemV1Service {

    private static final String ITEM_NOT_FOUND_MESSAGE = "Item not found with id: ";
    private static final String INITIAL_STOCK_REFERENCE = "INITIAL_STOCK";
    private static final String INITIAL_STOCK_NOTE = "Stock initial à la création de l'article";
    private static final String MANUAL_UPDATE_REFERENCE = "MANUAL_UPDATE";
    private static final String MANUAL_UPDATE_NOTE = "Ajustement manuel via mise à jour de l'article";

    /** Marqueur ajouté au item_code lors d'une suppression logique, pour libérer la valeur unique. */
    private static final String DELETED_CODE_MARKER = "_DEL_";

    /** Longueur max du item_code définie dans l'entité (length = 50). */
    private static final int ITEM_CODE_MAX_LENGTH = 50;

    private final ItemRepository itemRepository;
    private final TaxGroupRepository taxGroupRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final StockMovementV1Service stockMovementService;
    private final ModelMapper modelMapper;

    // ==================== CREATE ====================

    @Transactional
    public ItemResponseDTO createItem(ItemCreateDTO createDTO) {
        String normalizedCode = createDTO.getItemCode().trim().toUpperCase();

        if (itemRepository.existsByItemCode(normalizedCode)) {
            throw new IllegalArgumentException("Item code already exists: " + createDTO.getItemCode());
        }

        Item item = Objects.requireNonNull(
                modelMapper.map(createDTO, Item.class),
                "Failed to map ItemCreateDTO to Item entity"
        );
        // On force le code normalisé (le mapper pourrait ne pas l'avoir trim/upper)
        item.setItemCode(normalizedCode);

        Taxpayer taxpayer = taxpayerRepository.findById(createDTO.getTaxpayerId())
                .orElseThrow(() -> new EntityNotFoundException("Taxpayer not found with id: " + createDTO.getTaxpayerId()));
        item.setTaxpayer(taxpayer);

        if (createDTO.getDefaultTaxGroupId() != null) {
            TaxGroup taxGroup = taxGroupRepository.findById(createDTO.getDefaultTaxGroupId())
                    .orElseThrow(() -> new EntityNotFoundException("TaxGroup not found with id: " + createDTO.getDefaultTaxGroupId()));
            item.setDefaultTaxGroup(taxGroup);
        }

        if (createDTO.getDefaultSpecificTax() == null) {
            item.setDefaultSpecificTax(BigDecimal.ZERO);
        }

        BigDecimal initialStock = createDTO.getStockQuantity() != null
                ? createDTO.getStockQuantity()
                : BigDecimal.ZERO;

        // Persiste l'article avec stock = 0, puis FLUSH : la ligne doit exister en base
        // avant tout appel au StockMovementService.
        item.setStockQuantity(BigDecimal.ZERO);
        item = itemRepository.saveAndFlush(item);

        final UUID createdItemId = item.getId();
        final ItemType itemType = item.getItemType();

        boolean isService = itemType == ItemType.LOCSER || itemType == ItemType.IMPSERV;

        if (!isService && initialStock.compareTo(BigDecimal.ZERO) > 0) {
            stockMovementService.updateStock(
                    createdItemId,
                    initialStock,
                    StockMovementType.IN,
                    INITIAL_STOCK_REFERENCE,
                    INITIAL_STOCK_NOTE
            );
            item = itemRepository.findById(createdItemId)
                    .orElseThrow(() -> new EntityNotFoundException(ITEM_NOT_FOUND_MESSAGE + createdItemId));
        } else if (isService && initialStock.compareTo(BigDecimal.ZERO) > 0) {
            log.warn("Stock initial ignoré pour l'article '{}' de type service ({})",
                    item.getItemCode(), itemType);
        }

        return mapToResponseDTO(item);
    }

    // ==================== READ ====================

    @Transactional(readOnly = true)
    public Page<ItemResponseDTO> getAllItems(Specification<Item> spec, Pageable pageable) {
        Specification<Item> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return itemRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public ItemResponseDTO getItemById(UUID id) {
        Item item = itemRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(ITEM_NOT_FOUND_MESSAGE + id));
        return mapToResponseDTO(item);
    }

    // ==================== UPDATE ====================

    @Transactional
    public ItemResponseDTO updateItem(ItemUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "ItemUpdateDTO cannot be null");
        UUID itemId = Objects.requireNonNull(updateDTO.getId(), "Item ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        Item existing = itemRepository.findById(itemId)
                .orElseThrow(() -> new EntityNotFoundException(ITEM_NOT_FOUND_MESSAGE + itemId));

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "Item with id " + itemId + " has been modified by another transaction. " +
                            "Current version: " + existing.getVersion() + ", sent version: " + version
            );
        }

        if (updateDTO.getItemCode() != null) {
            String newCode = updateDTO.getItemCode().trim().toUpperCase();
            if (!newCode.equals(existing.getItemCode()) && itemRepository.existsByItemCode(newCode)) {
                throw new IllegalArgumentException("Item code already exists: " + updateDTO.getItemCode());
            }
            existing.setItemCode(newCode);
        }

        boolean hasChanges = false;
        boolean stockChanged = false;

        if (updateDTO.getDesignation() != null) { existing.setDesignation(updateDTO.getDesignation()); hasChanges = true; }
        if (updateDTO.getItemType() != null) { existing.setItemType(updateDTO.getItemType()); hasChanges = true; }
        if (updateDTO.getUnitOfMeasure() != null) { existing.setUnitOfMeasure(updateDTO.getUnitOfMeasure()); hasChanges = true; }
        if (updateDTO.getUnitPriceHT() != null) { existing.setUnitPriceHT(updateDTO.getUnitPriceHT()); hasChanges = true; }
        if (updateDTO.getDefaultSpecificTax() != null) { existing.setDefaultSpecificTax(updateDTO.getDefaultSpecificTax()); hasChanges = true; }
        if (updateDTO.getActive() != null) { existing.setActive(updateDTO.getActive()); hasChanges = true; }

        if (updateDTO.getStockQuantity() != null) {
            BigDecimal currentStock = existing.getStockQuantity() != null
                    ? existing.getStockQuantity()
                    : BigDecimal.ZERO;
            if (updateDTO.getStockQuantity().compareTo(currentStock) != 0) {
                stockChanged = true;
            }
        }

        if (updateDTO.getDefaultTaxGroupId() != null) {
            TaxGroup taxGroup = taxGroupRepository.findById(updateDTO.getDefaultTaxGroupId())
                    .orElseThrow(() -> new EntityNotFoundException("TaxGroup not found with id: " + updateDTO.getDefaultTaxGroupId()));
            existing.setDefaultTaxGroup(taxGroup);
            hasChanges = true;
        } else if (existing.getDefaultTaxGroup() != null) {
            existing.setDefaultTaxGroup(null);
            hasChanges = true;
        }

        if (updateDTO.getTaxpayerId() != null) {
            Taxpayer taxpayer = taxpayerRepository.findById(updateDTO.getTaxpayerId())
                    .orElseThrow(() -> new EntityNotFoundException("Taxpayer not found with id: " + updateDTO.getTaxpayerId()));
            existing.setTaxpayer(taxpayer);
            hasChanges = true;
        }

        if (hasChanges) {
            existing.validateAndSanitize();
            existing = itemRepository.saveAndFlush(existing);
        }

        if (stockChanged) {
            boolean isService = existing.getItemType() == ItemType.LOCSER
                    || existing.getItemType() == ItemType.IMPSERV;
            if (isService) {
                throw new UnsupportedOperationException(
                        "Impossible de définir un stock sur un service (" + existing.getItemType() + ").");
            }

            BigDecimal currentStock = existing.getStockQuantity() != null
                    ? existing.getStockQuantity()
                    : BigDecimal.ZERO;
            BigDecimal delta = updateDTO.getStockQuantity().subtract(currentStock);

            if (delta.compareTo(BigDecimal.ZERO) != 0) {
                stockMovementService.updateStock(
                        existing.getId(),
                        delta,
                        StockMovementType.ADJUST,
                        MANUAL_UPDATE_REFERENCE,
                        MANUAL_UPDATE_NOTE
                );

                final UUID updatedItemId = existing.getId();
                existing = itemRepository.findById(updatedItemId)
                        .orElseThrow(() -> new EntityNotFoundException(ITEM_NOT_FOUND_MESSAGE + updatedItemId));
            }
        }

        return mapToResponseDTO(existing);
    }

    // ==================== DELETE ====================

    /**
     * Supprime logiquement un article ET libère son item_code pour permettre
     * sa réutilisation ultérieure (contrainte unique en base).
     */
    @Transactional
    public void deleteItem(UUID id) {
        Item item = itemRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(ITEM_NOT_FOUND_MESSAGE + id));
        softDeleteAndFreeCode(item);
        itemRepository.save(item);
    }

    /**
     * Suppression logique en masse. On remplace le bulk UPDATE par une boucle
     * pour pouvoir appliquer la libération du item_code sur chaque entité.
     */
    @Transactional
    public void deleteItemsInBulk(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        List<Item> items = itemRepository.findAllById(ids);
        for (Item item : items) {
            softDeleteAndFreeCode(item);
        }
        itemRepository.saveAll(items);
    }

    /**
     * Applique la suppression logique et renomme item_code avec un suffixe unique
     * afin de libérer la valeur d'origine pour une future réutilisation.
     * Idempotent : si le code contient déjà le marqueur _DEL_, on ne le re-suffixe pas.
     */
    private void softDeleteAndFreeCode(Item item) {
        item.setDeleted(true);

        String currentCode = item.getItemCode();
        if (currentCode == null || currentCode.contains(DELETED_CODE_MARKER)) {
            return;
        }

        String suffix = DELETED_CODE_MARKER
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        int maxBaseLength = ITEM_CODE_MAX_LENGTH - suffix.length();
        String baseCode = currentCode.length() > maxBaseLength
                ? currentCode.substring(0, maxBaseLength)
                : currentCode;

        String freedCode = baseCode + suffix;
        item.setItemCode(freedCode);

        log.info("Suppression logique de l'article {} : item_code libéré -> '{}'",
                item.getId(), freedCode);
    }

    // ==================== MAPPING ====================

    private ItemResponseDTO mapToResponseDTO(Item item) {
        ItemResponseDTO dto = modelMapper.map(item, ItemResponseDTO.class);
        if (item.getDefaultTaxGroup() != null) {
            dto.setDefaultTaxGroup(modelMapper.map(item.getDefaultTaxGroup(), TaxGroupResponseDTO.class));
        }
        if (item.getTaxpayer() != null) {
            dto.setTaxpayerId(item.getTaxpayer().getId());
        }
        return dto;
    }
}
