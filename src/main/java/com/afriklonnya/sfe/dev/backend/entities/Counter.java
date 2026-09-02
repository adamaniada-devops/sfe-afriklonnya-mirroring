package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.enums.CounterType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

/**
 * <h2>📊 Compteur des transactions certifiées (SFE - DGI)</h2>
 *
 * <p>
 * Cette entité stocke les compteurs incrémentaux utilisés par le Système de Facturation d'Entreprise (SFE)
 * pour générer les <strong>éléments de sécurité</strong> de chaque facture électronique certifiée,
 * conformément aux spécifications techniques de la Direction Générale des Impôts (DGI) du Burkina Faso.
 * </p>
 *
 * <h3>📌 Rôle et conformité réglementaire</h3>
 * <ul>
 *   <li>
 *     <strong>CPIT (Compteur Par Type)</strong> : incrémenté pour chaque facture d'un type donné
 *     (FV, FT, FA, EV, ET, EA). Il garantit l'unicité séquentielle par type de document.
 *   </li>
 *   <li>
 *     <strong>FDOC (Compteur Total)</strong> : incrémenté pour chaque transaction certifiée,
 *     tous types confondus. Il donne le numéro global de la transaction dans le SFE.
 *   </li>
 *   <li>
 *     <strong>ITL (Étiquette du Type)</strong> : code identifiant le type de facture (FV, FT, etc.),
 *     utilisé dans le format de sortie.
 *   </li>
 * </ul>
 *
 * <h3>🎯 Format des compteurs dans les éléments de sécurité</h3>
 * <p>
 * Les compteurs sont formatés sous la forme : <strong>(CPIT)/(FDOC)(ITL)</strong>.
 * <br><br>
 * <strong>Exemple concret :</strong> <code>42/157 FV</code>
 * <ul>
 *   <li><code>42</code>  → 42ᵉ facture de vente (CPIT pour FV)</li>
 *   <li><code>157</code> → 157ᵉ transaction totale (FDOC)</li>
 *   <li><code>FV</code>  → Étiquette du type "Facture de vente"</li>
 * </ul>
 * </p>
 *
 * <h3>🔐 Contraintes métier</h3>
 * <ul>
 *   <li>Chaque contribuable (taxpayer) possède ses propres compteurs (<code>UNIQUE(taxpayer_id, counter_type)</code>).</li>
 *   <li>Les compteurs sont incrémentés de manière <strong>atomique et transactionnelle</strong> via {@link com.afriklonnya.sfe.dev.backend.services.v1.CounterService}.</li>
 *   <li>La valeur ne peut pas être décrémentée (incrément strict).</li>
 *   <li>La persistance est assurée même en cas d'arrêt du système (stockage en base).</li>
 * </ul>
 *
 * <h3>🧩 Intégration dans le flux SFE</h3>
 * <ul>
 *   <li>Lors de la <strong>certification</strong> d'une facture,
 *       {@link com.afriklonnya.sfe.dev.backend.services.v1.InvoiceCertifyAndDuplicateService}
 *       appelle {@link com.afriklonnya.sfe.dev.backend.services.v1.CounterService#incrementAndFormatCounters(UUID, CounterType)}.
 *   </li>
 *   <li>La chaîne formatée est ensuite injectée dans {@link com.afriklonnya.sfe.dev.backend.entities.embeddables.SecurityElements#compteurs}.</li>
 *   <li>Cette valeur est <strong>écrasée</strong> dans les éléments de sécurité, même si le MCF en fournit une autre,
 *       car le SFE est le maître de ses compteurs (<strong>souveraineté des compteurs</strong>).
 *   </li>
 * </ul>
 *
 * <h3>⚠️ Règles DGI spécifiques</h3>
 * <ul>
 *   <li>Les compteurs doivent être <strong>ininterrompus par année de gestion</strong>.</li>
 *   <li>Le FDOC est incrémenté <strong>pour chaque nouvelle transaction</strong>, y compris les avoirs.</li>
 *   <li>Le CPIT est incrémenté <strong>par type de facture</strong>, y compris les copies (duplicata) qui conservent le même CPIT que l'original.</li>
 * </ul>
 *
 * @see CounterType
 * @see CounterService
 * @see com.afriklonnya.sfe.dev.backend.entities.embeddables.SecurityElements
 * @see com.afriklonnya.sfe.dev.backend.services.v1.InvoiceCertifyAndDuplicateService
 * @since 1.0.0
 * @version 1.0
 */
@Entity
@Table(name = "sfe_counters", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"taxpayer_id", "counter_type"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Counter extends IdentifiableEntity {

    /**
     * Contribuable (taxpayer) propriétaire de ce compteur.
     * Chaque contribuable a ses propres séquences indépendantes.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", nullable = false)
    private Taxpayer taxpayer;

    /**
     * Type de compteur (FV, FT, FA, EV, ET, EA, TOTAL_TRANSACTIONS, etc.).
     * Définit le contexte d'incrémentation.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "counter_type", nullable = false, length = 20)
    private CounterType counterType;

    /**
     * Valeur actuelle du compteur.
     * Initialisée à 0 et incrémentée à chaque nouvelle transaction du type correspondant.
     */
    @Column(name = "counter_value", nullable = false)
    @Builder.Default
    private Long value = 0L;
}
