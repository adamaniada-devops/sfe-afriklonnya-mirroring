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
     *
     * @param taxpayerId   ID du contribuable
     * @param counterType  Type de compteur
     * @return La valeur actuelle du compteur, ou 0 s'il n'existe pas
     */
    @Transactional(readOnly = true)
    public long getCounterValue(UUID taxpayerId, CounterType counterType) {
        return counterRepository.findByTaxpayerIdAndCounterType(taxpayerId, counterType)
                .map(Counter::getValue)
                .orElse(0L);
    }

    /**
     * Récupère tous les compteurs d'un contribuable sous forme de Map.
     * Utile pour construire la chaîne des compteurs.
     *
     * @param taxpayerId ID du contribuable
     * @return Map<CounterType, Long>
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
     *
     * @param taxpayerId        ID du contribuable
     * @param invoiceCounterType Type de facture (FV, FT, FA, EV, ET, EA)
     * @param totalTransactions  Valeur du compteur total des transactions (FDOC)
     * @return Chaîne formatée ex: "42/157 FV" pour la 42ème facture de vente sur 157 transactions
     */
    public String formatCounters(UUID taxpayerId, CounterType invoiceCounterType, long totalTransactions) {
        long cpit = getCounterValue(taxpayerId, invoiceCounterType);
        String itl = invoiceCounterType.getItl();
        return String.format("%d/%d %s", cpit, totalTransactions, itl);
    }

    /**
     * Méthode complète pour incrémenter les compteurs et retourner la chaîne formatée.
     * Incrémente le compteur total des transactions et le compteur spécifique au type de facture.
     *
     * @param taxpayerId        ID du contribuable
     * @param invoiceCounterType Type de facture (FV, FT, FA, EV, ET, EA)
     * @return Chaîne des compteurs formatée
     */
    @Transactional
    public String incrementAndFormatCounters(UUID taxpayerId, CounterType invoiceCounterType) {
        // 1. Incrémenter le compteur total des transactions (FDOC)
        long totalTransactions = incrementCounter(taxpayerId, CounterType.TOTAL_TRANSACTIONS);

        // 2. Incrémenter le compteur spécifique au type de facture (CPIT)
        long cpit = incrementCounter(taxpayerId, invoiceCounterType);

        // 3. Formatage selon la spécification
        String itl = invoiceCounterType.getItl();
        String formatted = String.format("%d/%d %s", cpit, totalTransactions, itl);

        log.debug("Compteurs formatés pour {} : {}", invoiceCounterType.getCode(), formatted);
        return formatted;
    }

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
