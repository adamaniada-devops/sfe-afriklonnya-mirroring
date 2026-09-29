package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.entities.Counter;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.enums.CounterType;
import com.afriklonnya.sfe.dev.backend.repositories.CounterRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CounterService {

    private final CounterRepository counterRepository;
    private final TaxpayerRepository taxpayerRepository;

    // ═══════════════════════════════════════════════════════════════════
    // COMPTEURS — incrément local (obsolète avec le nouveau flux MCF, mais conservé)
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Incrémente un compteur pour un contribuable donné.
     *
     * @param taxpayerId   ID du contribuable
     * @param counterType  Type de compteur à incrémenter
     * @return La nouvelle valeur du compteur (après incrémentation)
     */
    @Transactional
    public long incrementCounter(UUID taxpayerId, CounterType counterType) {
        Counter counter = counterRepository.findByTaxpayerIdAndCounterType(taxpayerId, counterType)
                .orElseGet(() -> createCounter(taxpayerId, counterType));

        long newValue = counter.getValue() + 1;
        counter.setValue(newValue);
        counterRepository.save(counter);

        log.debug("Compteur {} incrémenté à {} pour le contribuable {}",
                counterType.getCode(), newValue, taxpayerId);
        return newValue;
    }

    /**
     * Récupère la valeur actuelle d'un compteur sans l'incrémenter.
     */
    @Transactional(readOnly = true)
    public long getCounterValue(UUID taxpayerId, CounterType counterType) {
        return counterRepository.findByTaxpayerIdAndCounterType(taxpayerId, counterType)
                .map(Counter::getValue)
                .orElse(0L);
    }

    /**
     * Récupère tous les compteurs d'un contribuable sous forme de Map.
     */
    @Transactional(readOnly = true)
    public Map<CounterType, Long> getAllCounters(UUID taxpayerId) {
        Map<CounterType, Long> result = new HashMap<>();
        for (CounterType type : CounterType.values()) {
            if (type.isInvoiceCounter() || type == CounterType.TOTAL_TRANSACTIONS) {
                result.put(type, getCounterValue(taxpayerId, type));
            }
        }
        return result;
    }

    /**
     * Génère la chaîne des compteurs au format requis par les spécifications DGI :
     * (CPIT)/(FDOC)(ITL)
     */
    public String formatCounters(UUID taxpayerId, CounterType invoiceCounterType, long totalTransactions) {
        long cpit = getCounterValue(taxpayerId, invoiceCounterType);
        String itl = invoiceCounterType.getItl();
        return String.format("%d/%d %s", cpit, totalTransactions, itl);
    }

    /**
     * Méthode complète pour incrémenter les compteurs localement et retourner la chaîne formatée.
     *
     * ⚠️ NOTE : Avec le nouveau flux MCF (SECeF BF ST 1.1), c'est le MCF qui gère les compteurs.
     * Cette méthode reste utile pour des cas hors-ligne ou pour la consultation locale.
     */
    @Transactional
    public String incrementAndFormatCounters(UUID taxpayerId, CounterType invoiceCounterType) {
        long totalTransactions = incrementCounter(taxpayerId, CounterType.TOTAL_TRANSACTIONS);
        long cpit = incrementCounter(taxpayerId, invoiceCounterType);
        String itl = invoiceCounterType.getItl();
        String formatted = String.format("%d/%d %s", cpit, totalTransactions, itl);
        log.debug("Compteurs formatés pour {} : {}", invoiceCounterType.getCode(), formatted);
        return formatted;
    }

    // ═══════════════════════════════════════════════════════════════════
    // NOUVEAU : SYNCHRONISATION AVEC LE MCF (SECeF BF ST 1.1)
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Synchronise les compteurs SFE avec les valeurs retournées par le MCF
     * dans la réponse de la commande 38h (fin de facture).
     *
     * Le MCF retourne :
     *  - FC : Compteur par type de facture (CPIT)
     *  - TC : Compteur total de transactions (FDOC)
     *  - FT : Type de facture (ITL)
     *
     * Cette méthode est appelée APRÈS une certification réussie pour aligner
     * nos compteurs locaux avec ceux du MCF (qui fait foi réglementairement).
     *
     * @param taxpayerId         ID du contribuable
     * @param invoiceCounterType Type de facture qui vient d'être certifiée (FV, FT, FA, EV, ET, EA)
     * @param fcValue            Valeur FC (compteur par type) retournée par le MCF
     * @param tcValue            Valeur TC (compteur total) retournée par le MCF
     */
    @Transactional
    public void synchronizeWithMcf(UUID taxpayerId,
                                   CounterType invoiceCounterType,
                                   long fcValue,
                                   long tcValue) {

        // 1. Synchroniser le compteur spécifique au type de facture (CPIT)
        Counter typeCounter = counterRepository
                .findByTaxpayerIdAndCounterType(taxpayerId, invoiceCounterType)
                .orElseGet(() -> createCounter(taxpayerId, invoiceCounterType));
        typeCounter.setValue(fcValue);
        counterRepository.save(typeCounter);

        // 2. Synchroniser le compteur total des transactions (FDOC)
        Counter totalCounter = counterRepository
                .findByTaxpayerIdAndCounterType(taxpayerId, CounterType.TOTAL_TRANSACTIONS)
                .orElseGet(() -> createCounter(taxpayerId, CounterType.TOTAL_TRANSACTIONS));
        totalCounter.setValue(tcValue);
        counterRepository.save(totalCounter);

        log.info("✅ Compteurs SFE synchronisés avec le MCF : {}={} / TOTAL={}",
                invoiceCounterType.getCode(), fcValue, tcValue);
    }

    // ═══════════════════════════════════════════════════════════════════
    // HELPERS PRIVÉS
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Crée un nouveau compteur pour un contribuable avec une valeur initiale à 0.
     */
    private Counter createCounter(UUID taxpayerId, CounterType counterType) {
        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException("Contribuable introuvable : " + taxpayerId));

        Counter counter = Counter.builder()
                .taxpayer(taxpayer)
                .counterType(counterType)
                .value(0L)
                .build();
        return counterRepository.save(counter);
    }

    /**
     * Réinitialise tous les compteurs d'un contribuable à 0 (utilitaire, pour tests).
     */
    @Transactional
    public void resetCounters(UUID taxpayerId) {
        for (CounterType type : CounterType.values()) {
            counterRepository.findByTaxpayerIdAndCounterType(taxpayerId, type)
                    .ifPresent(counter -> {
                        counter.setValue(0L);
                        counterRepository.save(counter);
                    });
        }
        log.info("Compteurs réinitialisés pour le contribuable {}", taxpayerId);
    }
}
