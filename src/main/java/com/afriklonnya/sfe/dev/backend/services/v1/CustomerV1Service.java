package com.afriklonnya.sfe.dev.backend.services.v1;

import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.dtos.customer.CustomerCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.customer.CustomerResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.customer.CustomerUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.Customer;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.CustomerRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;

import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.ValidationException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomerV1Service {

    private static final String CUSTOMER_NOT_FOUND_MESSAGE = "Customer not found with id: ";
    private static final String TAXPAYER_NOT_FOUND_MESSAGE = "Taxpayer not found with id: ";

    private final CustomerRepository customerRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ModelMapper modelMapper;
    private final UserUtils userUtils;

    @Transactional
    public CustomerResponseDTO createCustomer(CustomerCreateDTO createDTO) {
        // 1. Récupérer l'ID du contribuable de l'utilisateur connecté
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté");
        }

        // 2. Vérifier l'existence du contribuable
        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_MESSAGE + taxpayerId));

        // 3. Validation conditionnelle de l'IFU
        if (!createDTO.isIfuValid()) {
            throw new ValidationException(
                "IFU est obligatoire pour le type de client: " + createDTO.getCustomerType().getDescription()
            );
        }

        // 4. Vérifier l'unicité de l'IFU (si fourni)
        if (createDTO.getIfu() != null && customerRepository.existsByIfu(createDTO.getIfu())) {
            throw new IllegalArgumentException("L'IFU existe déjà: " + createDTO.getIfu());
        }

        // 5. Vérifier l'unicité du RCCM (si fourni)
        if (createDTO.getRccm() != null && customerRepository.existsByRccm(createDTO.getRccm())) {
            throw new IllegalArgumentException("Le RCCM existe déjà: " + createDTO.getRccm());
        }

        // 6. Mapper et associer le contribuable
        Customer customer = modelMapper.map(createDTO, Customer.class);
        customer.setTaxpayer(taxpayer);

        customer = customerRepository.save(customer);
        return mapToResponseDTO(customer);
    }

    @Transactional(readOnly = true)
    public Page<CustomerResponseDTO> getAllCustomers(Specification<Customer> spec, Pageable pageable) {
        Specification<Customer> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return customerRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public CustomerResponseDTO getCustomerById(UUID id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(CUSTOMER_NOT_FOUND_MESSAGE + id));
        return mapToResponseDTO(customer);
    }

    @Transactional
    public CustomerResponseDTO updateCustomer(CustomerUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "CustomerUpdateDTO cannot be null");
        UUID customerId = Objects.requireNonNull(updateDTO.getId(), "Customer ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        Customer existing = customerRepository.findById(customerId)
                .orElseThrow(() -> new EntityNotFoundException(CUSTOMER_NOT_FOUND_MESSAGE + customerId));

        Integer currentVersion = existing.getVersion();
        if (!currentVersion.equals(version)) {
            throw new OptimisticLockingFailureException(
                "Customer with id " + customerId + " has been modified by another transaction. " +
                "Current version: " + currentVersion + ", sent version: " + version
            );
        }

        boolean hasChanges = false;

        // Mise à jour du type de client
        if (updateDTO.getCustomerType() != null && !updateDTO.getCustomerType().equals(existing.getCustomerType())) {
            existing.setCustomerType(updateDTO.getCustomerType());
            hasChanges = true;
        }

        // Mise à jour de l'IFU avec vérification d'unicité
        if (updateDTO.getIfu() != null) {
            if (!updateDTO.getIfu().equals(existing.getIfu()) && customerRepository.existsByIfu(updateDTO.getIfu())) {
                throw new IllegalArgumentException("L'IFU existe déjà: " + updateDTO.getIfu());
            }
            existing.setIfu(updateDTO.getIfu());
            hasChanges = true;
        }

        // Mise à jour du RCCM avec vérification d'unicité
        if (updateDTO.getRccm() != null) {
            if (!updateDTO.getRccm().equals(existing.getRccm()) && customerRepository.existsByRccm(updateDTO.getRccm())) {
                throw new IllegalArgumentException("Le RCCM existe déjà: " + updateDTO.getRccm());
            }
            existing.setRccm(updateDTO.getRccm());
            hasChanges = true;
        }

        // Autres champs
        if (updateDTO.getName() != null) {
            existing.setName(updateDTO.getName());
            hasChanges = true;
        }
        if (updateDTO.getCompanyName() != null) {
            existing.setCompanyName(updateDTO.getCompanyName());
            hasChanges = true;
        }
        if (updateDTO.getAddress() != null) {
            existing.setAddress(updateDTO.getAddress());
            hasChanges = true;
        }
        if (updateDTO.getPhone() != null) {
            existing.setPhone(updateDTO.getPhone());
            hasChanges = true;
        }
        if (updateDTO.getEmail() != null) {
            existing.setEmail(updateDTO.getEmail());
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (hasChanges) {
            // Validation métier : si le type actuel exige l'IFU, il doit être présent
            if (existing.getCustomerType().isIfuRequired() && (existing.getIfu() == null || existing.getIfu().isBlank())) {
                throw new IllegalStateException(
                    "L'IFU est obligatoire pour le type de client: " + existing.getCustomerType().getDescription()
                );
            }
            existing.validateAndSanitize(); // Appel explicite (@PreUpdate sera aussi appelé)
            existing = customerRepository.save(existing);
        }

        return mapToResponseDTO(existing);
    }

    @Transactional
    public void deleteCustomer(UUID id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(CUSTOMER_NOT_FOUND_MESSAGE + id));
        customer.setDeleted(true);
        customerRepository.save(customer);
    }

    @Transactional
    public void deleteCustomersInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            customerRepository.softDeleteAllById(ids);
        }
    }

    // Méthode utilitaire pour mapper Customer → CustomerResponseDTO avec extraction du taxpayerId
    private CustomerResponseDTO mapToResponseDTO(Customer customer) {
        CustomerResponseDTO dto = modelMapper.map(customer, CustomerResponseDTO.class);
        if (customer.getTaxpayer() != null) {
            dto.setTaxpayerId(customer.getTaxpayer().getId());
        }
        return dto;
    }
}
