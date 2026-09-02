package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * <h2>⚙️ Paramètres système du SFE</h2>
 *
 * <p>
 * Cette entité permet de stocker des paramètres modifiables et persistants pour chaque contribuable.
 * Elle suit un pattern <strong>clé-valeur</strong> flexible, où chaque paramètre est identifié par une clé unique
 * combinée avec l'identifiant du contribuable.
 * </p>
 *
 * <h3>🎯 Utilisations principales</h3>
 * <ul>
 *   <li>
 *     <strong>Gestion des séquences</strong> : stocke les numéros de séquence des rapports Z et A
 *     (clés <code>Z_SEQUENCE</code>, <code>A_SEQUENCE</code>). Ces valeurs sont incrémentées à chaque génération.
 *   </li>
 *   <li>
 *     <strong>Suivi des dates</strong> : mémorise la date du dernier rapport Z ou A généré
 *     (clés <code>LAST_Z_DATE</code>, <code>LAST_A_DATE</code>). Ces dates servent à déterminer la période
 *     des rapports X quotidiens.
 *   </li>
 *   <li>
 *     <strong>Extension future</strong> : peut accueillir d'autres paramètres comme :
 *     <ul>
 *       <li>Seuils de blocage du MCF (ex: <code>MCF_BLOCK_DAYS</code>)</li>
 *       <li>Configuration des taux spécifiques (ex: <code>DEFAULT_TAX_RATE</code>)</li>
 *       <li>Version du logiciel SFE (<code>SFE_VERSION</code>)</li>
 *       <li>Mode de test ou de production (<code>MODE</code>)</li>
 *     </ul>
 *   </li>
 * </ul>
 *
 * <h3>📦 Structure des données</h3>
 * <p>
 * L'entité dispose de quatre champs de valeur pour couvrir tous les types de données :
 * <ul>
 *   <li><code>stringValue</code> (VARCHAR)  → pour les chaînes de caractères</li>
 *   <li><code>dateValue</code>   (TIMESTAMP) → pour les dates/heures</li>
 *   <li><code>intValue</code>    (INTEGER)   → pour les nombres entiers (séquences)</li>
 *   <li><code>decimalValue</code> (DECIMAL)  → pour les nombres décimaux (taux, pourcentages)</li>
 * </ul>
 * </p>
 *
 * <h3>🔐 Contraintes</h3>
 * <ul>
 *   <li>Le couple <code>(taxpayer_id, param_key)</code> est <strong>unique</strong>.</li>
 *   <li>Un seul paramètre peut exister par clé et par contribuable.</li>
 *   <li>Les paramètres sont initialisés automatiquement via {@link com.afriklonnya.sfe.dev.backend.configs.initializers.SystemParameterInitializer}.</li>
 * </ul>
 *
 * <h3>🧩 Intégration dans le flux SFE</h3>
 * <ul>
 *   <li>Le {@link com.afriklonnya.sfe.dev.backend.services.v1.ReportService} utilise ces paramètres pour
 *       gérer les séquences et les dates des rapports.</li>
 *   <li>Le {@link com.afriklonnya.sfe.dev.backend.repositories.SystemParameterRepository} fournit l'accès
 *       aux méthodes de recherche et de mise à jour.</li>
 * </ul>
 *
 * <h3>🔧 Exemple d'utilisation</h3>
 * <pre>
 * // Récupérer la séquence Z actuelle
 * SystemParameter seq = systemParamRepo.findByTaxpayerIdAndKey(taxpayerId, "Z_SEQUENCE")
 *     .orElseGet(() -> createNewParam(taxpayerId, "Z_SEQUENCE", 0));
 * int nextSeq = seq.getIntValue() + 1;
 * seq.setIntValue(nextSeq);
 * systemParamRepo.save(seq);
 * </pre>
 *
 * @see SystemParameterRepository
 * @see com.afriklonnya.sfe.dev.backend.services.v1.ReportService
 * @see com.afriklonnya.sfe.dev.backend.configs.initializers.SystemParameterInitializer
 * @since 1.0.0
 * @version 1.0
 */
@Entity
@Table(name = "sfe_system_parameters", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"taxpayer_id", "param_key"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class SystemParameter extends IdentifiableEntity {

    /**
     * Contribuable associé au paramètre.
     * Chaque paramètre est spécifique à un contribuable (multi-tenant).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", nullable = false)
    private Taxpayer taxpayer;

    /**
     * Clé unique du paramètre (ex: "Z_SEQUENCE", "LAST_Z_DATE", "SFE_VERSION").
     * Doit être en majuscules, sans espaces.
     */
    @Column(name = "param_key", length = 50, nullable = false)
    private String key;

    /**
     * Valeur de type chaîne de caractères.
     * Utilisé pour les paramètres textuels (ex: version, mode).
     */
    @Column(name = "param_value", length = 255)
    private String stringValue;

    /**
     * Valeur de type date/heure.
     * Utilisé pour les paramètres temporels (ex: LAST_Z_DATE).
     */
    @Column(name = "param_date")
    private LocalDateTime dateValue;

    /**
     * Valeur de type entier.
     * Utilisé pour les séquences, seuils, compteurs (ex: Z_SEQUENCE).
     */
    @Column(name = "param_int")
    private Integer intValue;

    /**
     * Valeur de type nombre décimal.
     * Utilisé pour les taux, pourcentages, coefficients (ex: DEFAULT_TAX_RATE).
     */
    @Column(name = "param_decimal", precision = 19, scale = 4)
    private BigDecimal decimalValue;
}
