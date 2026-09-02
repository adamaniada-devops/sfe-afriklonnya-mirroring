package com.afriklonnya.sfe.dev.backend.controllers.v1;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.afriklonnya.sfe.dev.backend.dtos.customer.CustomerCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.customer.CustomerResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.customer.CustomerUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.Customer;
import com.afriklonnya.sfe.dev.backend.services.v1.CustomerV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.CustomerSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/customers")
@RequiredArgsConstructor
@Tag(name = "Customers", description = "API pour la gestion des clients")
public class CustomerV1Controller {

    private final CustomerV1Service customerService;

    @PostMapping
    @Operation(summary = "Créer un client")
    @PreAuthorize("hasAuthority('SFE_CUSTOMER_CREATE')")
    public ResponseEntity<CustomerResponseDTO> createCustomer(@Valid @RequestBody CustomerCreateDTO createDTO) {
        CustomerResponseDTO response = customerService.createCustomer(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister tous les clients (paginé)")
    @PreAuthorize("hasAuthority('SFE_CUSTOMER_VIEW')")
    public ResponseEntity<Page<CustomerResponseDTO>> getAllCustomers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort
    ) {
        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<Customer> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                CustomerSpecification::build
        );
        Page<CustomerResponseDTO> response = customerService.getAllCustomers(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un client par ID")
    @PreAuthorize("hasAuthority('SFE_CUSTOMER_VIEW')")
    public ResponseEntity<CustomerResponseDTO> getCustomerById(@PathVariable UUID id) {
        CustomerResponseDTO response = customerService.getCustomerById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour un client")
    @PreAuthorize("hasAuthority('SFE_CUSTOMER_UPDATE')")
    public ResponseEntity<CustomerResponseDTO> updateCustomer(@Valid @RequestBody CustomerUpdateDTO updateDTO) {
        CustomerResponseDTO response = customerService.updateCustomer(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un client par ID")
    @PreAuthorize("hasAuthority('SFE_CUSTOMER_DELETE')")
    public ResponseEntity<Void> deleteCustomer(@PathVariable UUID id) {
        customerService.deleteCustomer(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs clients par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_CUSTOMER_BULK_DELETE')")
    public ResponseEntity<Void> deleteCustomersInBulk(@RequestBody List<UUID> ids) {
        customerService.deleteCustomersInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
