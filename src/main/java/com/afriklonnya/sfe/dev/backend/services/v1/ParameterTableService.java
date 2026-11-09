package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.entities.ParameterTableEntry;
import com.afriklonnya.sfe.dev.backend.repositories.ParameterTableEntryRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Tableaux de paramétrage SFE (spec §2.35) : libellés et activation configurables,
 * codes fixés par l'annexe officielle.
 *
 * <p>Une entrée inactive n'est plus admise sur une facture (« Exigence 2.35 »).</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ParameterTableService {

    public static final String CUSTOMER_TYPE = "CUSTOMER_TYPE";
    public static final String ITEM_TYPE = "ITEM_TYPE";
    public static final String AVOIR_NATURE = "AVOIR_NATURE";
    public static final String COMMENT_LINE = "COMMENT_LINE";

    private final ParameterTableEntryRepository repository;

    /** Valeurs officielles (annexe « Tableaux de paramétrage » de la spec SFE). */
    private static final Map<String, List<Seed>> OFFICIAL = Map.of(
            CUSTOMER_TYPE, List.of(
                    new Seed("CC", "Client comptant", "[CC] Client comptant", true),
                    new Seed("PM", "Personne morale", "[PM] Personne morale", true),
                    new Seed("PP", "Personne physique", "[PP] Personne physique", true),
                    new Seed("PC", "Personne physique commerçant", "[PC] Personne physique commerçant", true)),
            ITEM_TYPE, List.of(
                    new Seed("LOCBIE", "Bien (local)", "[LOCBIE]", true),
                    new Seed("LOCSER", "Service (local)", "[LOCSER]", true),
                    new Seed("IMPBIE", "Bien (importation)", "[IMPBIE]", true),
                    new Seed("IMPSERV", "Service (importation)", "[IMPSER]", true)),
            AVOIR_NATURE, List.of(
                    new Seed("COR", "Correction", "Correction", true),
                    new Seed("RAN", "Annulation", "Annulation", true),
                    new Seed("RAM", "Avoir suite reprise de biens/services", "Avoir suite reprise", true),
                    new Seed("RRR", "Remise, ristourne, rabais", "RRR", true)),
            COMMENT_LINE, List.of(
                    new Seed("A", "Réf. exo.", "Référence du certificat d'exonération", true),
                    new Seed("B", "Base juridique", "Base juridique", true),
                    new Seed("C", "Réservé", "", false),
                    new Seed("D", "Réservé", "", false),
                    new Seed("E", "Réservé", "", false),
                    new Seed("F", "Réservé", "", false),
                    new Seed("G", "Réservé", "", false),
                    new Seed("H", "Réservé", "", false))
    );

    private record Seed(String code, String label, String mention, boolean active) {}

    /** Crée les entrées officielles manquantes sans écraser les libellés déjà configurés. */
    @Transactional
    public void seedOfficialEntries() {
        int created = 0;
        for (Map.Entry<String, List<Seed>> table : OFFICIAL.entrySet()) {
            for (Seed seed : table.getValue()) {
                if (repository.findByTableCodeAndEntryCode(table.getKey(), seed.code()).isEmpty()) {
                    ParameterTableEntry entry = new ParameterTableEntry();
                    entry.setTableCode(table.getKey());
                    entry.setEntryCode(seed.code());
                    entry.setLabel(seed.label());
                    entry.setMention(seed.mention());
                    entry.setActive(seed.active());
                    repository.save(entry);
                    created++;
                }
            }
        }
        if (created > 0) {
            log.info("Tableaux de paramétrage : {} entrée(s) officielle(s) initialisée(s).", created);
        }
    }

    @Transactional(readOnly = true)
    public List<ParameterTableEntry> list(String tableCode) {
        return repository.findByTableCodeOrderByEntryCodeAsc(requireKnownTable(tableCode));
    }

    /** Met à jour le libellé et l'état actif. Le code, lui, est fixé par l'annexe officielle. */
    @Transactional
    public ParameterTableEntry update(String tableCode, String entryCode, String label, Boolean active) {
        ParameterTableEntry entry = repository.findByTableCodeAndEntryCode(requireKnownTable(tableCode), entryCode)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Entrée de paramétrage introuvable : " + tableCode + "/" + entryCode));
        if (label != null && !label.isBlank()) {
            entry.setLabel(label.trim());
        }
        if (active != null) {
            entry.setActive(active);
        }
        return repository.save(entry);
    }

    /** Vrai si le code existe dans la table et est actif. */
    @Transactional(readOnly = true)
    public boolean isActive(String tableCode, String entryCode) {
        return repository.findByTableCodeAndEntryCode(tableCode, entryCode)
                .map(ParameterTableEntry::isActive)
                .orElse(false);
    }

    /** Refuse un code absent ou inactif (Exigence 2.35). */
    @Transactional(readOnly = true)
    public void assertActive(String tableCode, String entryCode, String context) {
        if (!isActive(tableCode, entryCode)) {
            throw new IllegalStateException("Exigence 2.35 : le code '" + entryCode + "' (" + context
                    + ") n'est pas admis : il est absent ou inactif dans le tableau de paramétrage.");
        }
    }

    private String requireKnownTable(String tableCode) {
        if (!OFFICIAL.containsKey(tableCode)) {
            throw new IllegalArgumentException("Tableau de paramétrage inconnu : " + tableCode);
        }
        return tableCode;
    }
}
