package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.BankAccountDTO.*;
import com.afriklonnya.sfe.dev.backend.dtos.TaxpayerDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.BankAccount;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import com.afriklonnya.sfe.dev.backend.repositories.BankAccountRepository;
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

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TaxpayerV1Service {

    private static final String TAXPAYER_NOT_FOUND_MESSAGE = "Taxpayer not found with id: ";

    private final TaxpayerRepository taxpayerRepository;
    private final BankAccountRepository bankAccountRepository;
    private final ModelMapper modelMapper;

    @Transactional
    public TaxpayerResponseDTO createTaxpayer(TaxpayerCreateDTO createDTO) {
        if (taxpayerRepository.existsByIfu(createDTO.getIfu())) {
            throw new IllegalArgumentException("IFU already exists: " + createDTO.getIfu());
        }
        if (createDTO.getRccm() != null && taxpayerRepository.existsByRccm(createDTO.getRccm())) {
            throw new IllegalArgumentException("RCCM already exists: " + createDTO.getRccm());
        }

        Taxpayer taxpayer = Objects.requireNonNull(
                modelMapper.map(createDTO, Taxpayer.class),
                "Failed to map TaxpayerCreateDTO to Taxpayer entity"
        );
        taxpayer.setInvoicePdfTemplate(createDTO.getInvoicePdfTemplate() != null
                ? createDTO.getInvoicePdfTemplate() : PdfTemplate.STANDARD);
        taxpayer.setReportPdfTemplate(createDTO.getReportPdfTemplate() != null
                ? createDTO.getReportPdfTemplate() : PdfTemplate.STANDARD);
        taxpayer.setPdfBrandColor(createDTO.getPdfBrandColor());
        taxpayer.setPdfFooter(createDTO.getPdfFooter());

        if (createDTO.getBankAccounts() != null && !createDTO.getBankAccounts().isEmpty()) {
            List<BankAccount> accounts = new ArrayList<>();
            for (BankAccountCreateDTO accDTO : createDTO.getBankAccounts()) {
                if (bankAccountRepository.existsByAccountNumber(accDTO.getAccountNumber())) {
                    throw new IllegalArgumentException("Bank account number already exists: " + accDTO.getAccountNumber());
                }
                BankAccount account = modelMapper.map(accDTO, BankAccount.class);
                account.setTaxpayer(taxpayer);
                accounts.add(account);
            }
            taxpayer.setBankAccounts(accounts);
        }

        Taxpayer saved = taxpayerRepository.save(taxpayer);
        return convertToResponseDTO(saved);
    }

    @Transactional(readOnly = true)
    public Page<TaxpayerResponseDTO> getAllTaxpayers(Specification<Taxpayer> spec, Pageable pageable) {
        Specification<Taxpayer> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return taxpayerRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::convertToResponseDTO);
    }

    @Transactional(readOnly = true)
    public TaxpayerResponseDTO getTaxpayerById(UUID id) {
        Taxpayer taxpayer = taxpayerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_MESSAGE + id));
        return convertToResponseDTO(taxpayer);
    }

    @Transactional
    public TaxpayerResponseDTO updateTaxpayer(TaxpayerUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "TaxpayerUpdateDTO cannot be null");
        UUID taxpayerId = Objects.requireNonNull(updateDTO.getId(), "Taxpayer ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        Taxpayer existing = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_MESSAGE + taxpayerId));

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "Taxpayer with id " + taxpayerId + " has been modified by another transaction. " +
                            "Current version: " + existing.getVersion() + ", sent version: " + version
            );
        }

        boolean hasChanges = updateSimpleFields(updateDTO, existing);
        boolean bankAccountsChanged = updateBankAccounts(updateDTO.getBankAccounts(), existing);

        if (hasChanges || bankAccountsChanged) {
            existing.sanitizeInput();
            existing = taxpayerRepository.save(existing);
        }

        return convertToResponseDTO(existing);
    }

    private boolean updateSimpleFields(TaxpayerUpdateDTO dto, Taxpayer existing) {
        boolean changed = false;

        if (dto.getTradeName() != null) {
            existing.setTradeName(dto.getTradeName());
            changed = true;
        }
        if (dto.getIfu() != null && !dto.getIfu().equals(existing.getIfu())) {
            if (taxpayerRepository.existsByIfu(dto.getIfu())) {
                throw new IllegalArgumentException("IFU already exists: " + dto.getIfu());
            }
            existing.setIfu(dto.getIfu());
            changed = true;
        }
        if (dto.getRccm() != null && !dto.getRccm().equals(existing.getRccm())) {
            if (taxpayerRepository.existsByRccm(dto.getRccm())) {
                throw new IllegalArgumentException("RCCM already exists: " + dto.getRccm());
            }
            existing.setRccm(dto.getRccm());
            changed = true;
        }
        if (dto.getAddress() != null) {
            existing.setAddress(dto.getAddress());
            changed = true;
        }
        if (dto.getPhone() != null) {
            existing.setPhone(dto.getPhone());
            changed = true;
        }
        if (dto.getEmail() != null) {
            existing.setEmail(dto.getEmail());
            changed = true;
        }
        if (dto.getTaxOffice() != null) {
            existing.setTaxOffice(dto.getTaxOffice());
            changed = true;
        }
        if (dto.getTaxRegime() != null) {
            existing.setTaxRegime(dto.getTaxRegime());
            changed = true;
        }
        if (dto.getLogoUrl() != null) {
            existing.setLogoUrl(dto.getLogoUrl());
            changed = true;
        }
        if (dto.getInvoicePdfTemplate() != null
                && dto.getInvoicePdfTemplate() != existing.getInvoicePdfTemplate()) {
            existing.setInvoicePdfTemplate(dto.getInvoicePdfTemplate());
            changed = true;
        }
        if (dto.getReportPdfTemplate() != null
                && dto.getReportPdfTemplate() != existing.getReportPdfTemplate()) {
            existing.setReportPdfTemplate(dto.getReportPdfTemplate());
            changed = true;
        }
        if (dto.getPdfBrandColor() != null && !dto.getPdfBrandColor().equals(existing.getPdfBrandColor())) {
            existing.setPdfBrandColor(dto.getPdfBrandColor());
            changed = true;
        }
        if (dto.getPdfFooter() != null && !dto.getPdfFooter().equals(existing.getPdfFooter())) {
            existing.setPdfFooter(dto.getPdfFooter());
            changed = true;
        }
        if (dto.getActive() != null) {
            existing.setActive(dto.getActive());
            changed = true;
        }
        return changed;
    }

    private boolean updateBankAccounts(List<BankAccountUpdateDTO> accountDTOs, Taxpayer taxpayer) {
        if (accountDTOs == null) {
            return false;
        }

        List<BankAccount> currentAccounts = bankAccountRepository.findByTaxpayerId(taxpayer.getId());
        Map<UUID, BankAccount> existingAccountMap = currentAccounts.stream()
                .collect(Collectors.toMap(BankAccount::getId, acc -> acc));

        Set<UUID> incomingIds = accountDTOs.stream()
                .filter(dto -> dto.getId() != null)
                .map(BankAccountUpdateDTO::getId)
                .collect(Collectors.toSet());

        List<BankAccount> toDelete = currentAccounts.stream()
                .filter(acc -> !incomingIds.contains(acc.getId()))
                .toList();

        if (!toDelete.isEmpty()) {
            List<UUID> deleteIds = toDelete.stream().map(BankAccount::getId).toList();
            bankAccountRepository.softDeleteAllById(deleteIds);
        }

        List<BankAccount> processedAccounts = new ArrayList<>();
        for (BankAccountUpdateDTO dto : accountDTOs) {
            if (dto.getId() != null && existingAccountMap.containsKey(dto.getId())) {
                BankAccount account = existingAccountMap.get(dto.getId());

                if (!account.getVersion().equals(dto.getVersion())) {
                    throw new OptimisticLockingFailureException(
                            "Bank account " + dto.getId() + " has been modified elsewhere. " +
                                    "Current version: " + account.getVersion() + ", sent version: " + dto.getVersion()
                    );
                }

                if (dto.getAccountNumber() != null && !dto.getAccountNumber().equals(account.getAccountNumber())) {
                    if (bankAccountRepository.existsByAccountNumber(dto.getAccountNumber())) {
                        throw new IllegalArgumentException("Account number already exists: " + dto.getAccountNumber());
                    }
                    account.setAccountNumber(dto.getAccountNumber());
                }
                if (dto.getBankName() != null) {
                    account.setBankName(dto.getBankName());
                }
                if (dto.getCurrency() != null) {
                    account.setCurrency(dto.getCurrency());
                }
                processedAccounts.add(account);
            } else if (dto.getId() == null) {
                if (dto.getAccountNumber() == null || dto.getAccountNumber().trim().isEmpty()) {
                    throw new IllegalArgumentException("Account number is required for new bank account");
                }
                if (bankAccountRepository.existsByAccountNumber(dto.getAccountNumber())) {
                    throw new IllegalArgumentException("Account number already exists: " + dto.getAccountNumber());
                }
                BankAccount newAccount = new BankAccount();
                newAccount.setAccountNumber(dto.getAccountNumber());
                newAccount.setBankName(dto.getBankName());
                newAccount.setCurrency(dto.getCurrency());
                newAccount.setTaxpayer(taxpayer);
                processedAccounts.add(newAccount);
            } else {
                throw new EntityNotFoundException("Bank account not found with id: " + dto.getId());
            }
        }

        taxpayer.getBankAccounts().clear();
        taxpayer.getBankAccounts().addAll(processedAccounts);
        return true;
    }

    @Transactional
    public void deleteTaxpayer(UUID id) {
        Taxpayer taxpayer = taxpayerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_MESSAGE + id));
        taxpayer.setDeleted(true);
        taxpayerRepository.save(taxpayer);
    }

    @Transactional
    public void deleteTaxpayersInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            taxpayerRepository.softDeleteAllById(ids);
        }
    }

    private TaxpayerResponseDTO convertToResponseDTO(Taxpayer taxpayer) {
        TaxpayerResponseDTO response = modelMapper.map(taxpayer, TaxpayerResponseDTO.class);
        response.setInvoicePdfTemplate(taxpayer.getInvoicePdfTemplate() != null
                ? taxpayer.getInvoicePdfTemplate() : PdfTemplate.STANDARD);
        response.setReportPdfTemplate(taxpayer.getReportPdfTemplate() != null
                ? taxpayer.getReportPdfTemplate() : PdfTemplate.STANDARD);
        response.setPdfBrandColor(taxpayer.getPdfBrandColor());
        response.setPdfFooter(taxpayer.getPdfFooter());
        response.setHasPdfLogo(taxpayer.isHasPdfLogo());

        // Mapping des comptes bancaires
        if (taxpayer.getBankAccounts() != null) {
            List<BankAccountResponseDTO> accountDTOs = taxpayer.getBankAccounts().stream()
                    .map(acc -> modelMapper.map(acc, BankAccountResponseDTO.class))
                    .toList();
            response.setBankAccounts(accountDTOs);
        }

        return response;
    }

    private String formatLicenseKey(String rawKey) {
        if (rawKey == null || rawKey.length() != 36) {
            return rawKey; // ou lever une exception selon le besoin
        }
        return rawKey.replaceAll("(.{6})(?!$)", "$1-");
    }
}
