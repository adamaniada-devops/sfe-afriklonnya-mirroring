package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ItemDTO.*;
import com.afriklonnya.sfe.dev.backend.dtos.taxgroup.TaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.entities.Item;
import com.afriklonnya.sfe.dev.backend.entities.TaxGroup;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.ItemRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxGroupRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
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
public class ItemV1Service {

    private static final String ITEM_NOT_FOUND_MESSAGE = "Item not found with id: ";

    private final ItemRepository itemRepository;
    private final TaxGroupRepository taxGroupRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ModelMapper modelMapper;

    @Transactional
    public ItemResponseDTO createItem(ItemCreateDTO createDTO) {
        if (itemRepository.existsByItemCode(createDTO.getItemCode().trim().toUpperCase())) {
            throw new IllegalArgumentException("Item code already exists: " + createDTO.getItemCode());
        }

        Item item = Objects.requireNonNull(
                modelMapper.map(createDTO, Item.class),
                "Failed to map ItemCreateDTO to Item entity"
        );

        Taxpayer taxpayer = taxpayerRepository.findById(createDTO.getTaxpayerId())
                .orElseThrow(() -> new EntityNotFoundException("Taxpayer not found with id: " + createDTO.getTaxpayerId()));
        item.setTaxpayer(taxpayer);

        if (createDTO.getDefaultTaxGroupId() != null) {
            TaxGroup taxGroup = taxGroupRepository.findById(createDTO.getDefaultTaxGroupId())
                    .orElseThrow(() -> new EntityNotFoundException("TaxGroup not found with id: " + createDTO.getDefaultTaxGroupId()));
            item.setDefaultTaxGroup(taxGroup);
        }

        // plus de traitement pour psvbGroup

        if (createDTO.getStockQuantity() == null) item.setStockQuantity(BigDecimal.ZERO);
        if (createDTO.getDefaultSpecificTax() == null) item.setDefaultSpecificTax(BigDecimal.ZERO);

        item = itemRepository.save(item);
        return mapToResponseDTO(item);
    }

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

        if (updateDTO.getDesignation() != null) { existing.setDesignation(updateDTO.getDesignation()); hasChanges = true; }
        if (updateDTO.getItemType() != null) { existing.setItemType(updateDTO.getItemType()); hasChanges = true; }
        if (updateDTO.getUnitOfMeasure() != null) { existing.setUnitOfMeasure(updateDTO.getUnitOfMeasure()); hasChanges = true; }
        if (updateDTO.getUnitPriceHT() != null) { existing.setUnitPriceHT(updateDTO.getUnitPriceHT()); hasChanges = true; }
        if (updateDTO.getDefaultSpecificTax() != null) { existing.setDefaultSpecificTax(updateDTO.getDefaultSpecificTax()); hasChanges = true; }
        if (updateDTO.getStockQuantity() != null) { existing.setStockQuantity(updateDTO.getStockQuantity()); hasChanges = true; }
        if (updateDTO.getActive() != null) { existing.setActive(updateDTO.getActive()); hasChanges = true; }

        if (updateDTO.getDefaultTaxGroupId() != null) {
            TaxGroup taxGroup = taxGroupRepository.findById(updateDTO.getDefaultTaxGroupId())
                    .orElseThrow(() -> new EntityNotFoundException("TaxGroup not found with id: " + updateDTO.getDefaultTaxGroupId()));
            existing.setDefaultTaxGroup(taxGroup);
            hasChanges = true;
        } else if (updateDTO.getDefaultTaxGroupId() == null && existing.getDefaultTaxGroup() != null) {
            existing.setDefaultTaxGroup(null);
            hasChanges = true;
        }

        // Mise à jour du contribuable (optionnelle)
        if (updateDTO.getTaxpayerId() != null) {
            Taxpayer taxpayer = taxpayerRepository.findById(updateDTO.getTaxpayerId())
                    .orElseThrow(() -> new EntityNotFoundException("Taxpayer not found with id: " + updateDTO.getTaxpayerId()));
            existing.setTaxpayer(taxpayer);
            hasChanges = true;
        }

        if (hasChanges) {
            existing.validateAndSanitize();
            existing = itemRepository.save(existing);
        }

        return mapToResponseDTO(existing);
    }

    @Transactional
    public void deleteItem(UUID id) {
        Item item = itemRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(ITEM_NOT_FOUND_MESSAGE + id));
        item.setDeleted(true);
        itemRepository.save(item);
    }

    @Transactional
    public void deleteItemsInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            itemRepository.softDeleteAllById(ids);
        }
    }

    private ItemResponseDTO mapToResponseDTO(Item item) {
        ItemResponseDTO dto = modelMapper.map(item, ItemResponseDTO.class);
        if (item.getDefaultTaxGroup() != null) {
            dto.setDefaultTaxGroup(modelMapper.map(item.getDefaultTaxGroup(), TaxGroupResponseDTO.class));
        }
        // pas de mapping pour psvbGroup
        if (item.getTaxpayer() != null) {
            dto.setTaxpayerId(item.getTaxpayer().getId());
        }
        return dto;
    }
}
