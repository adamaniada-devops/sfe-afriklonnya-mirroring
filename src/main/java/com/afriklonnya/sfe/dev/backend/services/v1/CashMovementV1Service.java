package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.entities.CashMovement;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.enums.CashOperationType;
import com.afriklonnya.sfe.dev.backend.repositories.CashMovementRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Dépôts et retraits de numéraire (spec SFE §2.13).
 * Chaque opération est enregistrée et journalisée (journal électronique, spec §2.23).
 */
@Service
@RequiredArgsConstructor
public class CashMovementV1Service {

    private final CashMovementRepository cashMovementRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ElectronicJournalV1Service journalService;

    @Transactional
    public CashMovement record(UUID taxpayerId, CashOperationType operationType, BigDecimal amount,
                               String reason, String reference) {
        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException("Contribuable introuvable : " + taxpayerId));
        if (operationType == null) {
            throw new IllegalArgumentException("Le type d'opération (DEPOT ou RETRAIT) est obligatoire.");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalStateException("Exigence 2.13 : le montant du dépôt ou du retrait doit être strictement positif.");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalStateException("Exigence 2.13 : le montant ne peut pas dépasser 2 décimales.");
        }

        CashMovement movement = new CashMovement();
        movement.setTaxpayer(taxpayer);
        movement.setOperationType(operationType);
        movement.setAmount(amount.setScale(2, java.math.RoundingMode.HALF_UP));
        movement.setOperationDate(Instant.now());
        movement.setReason(reason);
        movement.setReference(reference);
        movement = cashMovementRepository.save(movement);

        UUID currentUser = UserUtils.getCurrentUserId();
        journalService.logEvent(ElectronicJournalDTO.EventContext.builder()
                .userId(currentUser != null ? currentUser.toString() : "system")
                .eventType("CASH_" + operationType.name())
                .entityType("CASH_MOVEMENT")
                .entityId(movement.getId())
                .snapshot(movement.getAmount().toPlainString() + " " + operationType.name())
                .additionalInfo("Montant " + movement.getAmount().toPlainString()
                        + (reason != null ? " — " + reason : ""))
                .build());
        return movement;
    }

    @Transactional(readOnly = true)
    public List<CashMovement> listByTaxpayer(UUID taxpayerId) {
        return cashMovementRepository.findByTaxpayerIdOrderByOperationDateDesc(taxpayerId);
    }
}
