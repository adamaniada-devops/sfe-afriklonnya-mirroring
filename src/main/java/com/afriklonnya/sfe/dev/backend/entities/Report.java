/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-08-31 15:01:49
 * @LastEditTime: 2026-10-01 13:33:21
 * @LastEditors: NIADA Adama
 * @Description: 
 */
package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.enums.ReportType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * <h2>📋 Rapport statistique (X, Z, A) - Conformité DGI</h2>
 *
 * <p>
 * Cette entité stocke les rapports générés par le Système de Facturation d'Entreprise (SFE)
 * conformément aux spécifications techniques de la Direction Générale des Impôts (DGI) du Burkina Faso.
 * </p>
 *
 * <h3>📌 Types de rapports</h3>
 * <ul>
 *   <li>
 *     <strong>X_DAILY</strong> : Rapport X quotidien (depuis le dernier Z jusqu'à l'instant présent).
 *     Peut être généré plusieurs fois par jour.
 *   </li>
 *   <li>
 *     <strong>X_PERIODIC</strong> : Rapport X périodique (période libre définie par l'utilisateur).
 *   </li>
 *   <li>
 *     <strong>Z</strong> : Rapport Z de clôture (généré une fois par jour, après la dernière transaction).
 *     Il incrémente la séquence Z et marque la clôture journalière.
 *   </li>
 *   <li>
 *     <strong>A</strong> : Rapport A (détail des articles vendus/retournés avec stock actuel).
 *     Généré à la demande, incrémente la séquence A.
 *   </li>
 * </ul>
 *
 * <h3>📄 Contenu des rapports</h3>
 * <p>
 * Le contenu est stocké au format <strong>JSON</strong> dans la colonne {@code content} (type JSONB pour PostgreSQL).
 * </p>
 * <ul>
 *   <li><strong>Rapports X/Z</strong> : Structure issue de {@link com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportXZContent}</li>
 *   <li><strong>Rapport A</strong> : Structure issue de {@link com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportAContent}</li>
 * </ul>
 *
 * <h3>🔢 Séquence incrémentale (Z et A)</h3>
 * <p>
 * Les rapports Z et A possèdent un numéro de séquence ({@code sequenceNumber}) incrémenté à chaque génération,
 * garanti sans trou grâce au service {@link com.afriklonnya.sfe.dev.backend.services.v1.CounterService}.
 * </p>
 *
 * <h3>🔐 Intégrité et traçabilité</h3>
 * <ul>
 *   <li>Le champ {@code securityHash} peut contenir un hash SHA-256 du contenu pour garantir l'intégrité.</li>
 *   <li>La génération de chaque rapport est <strong>journalisée</strong> dans le journal électronique inaltérable
 *       (via {@link com.afriklonnya.sfe.dev.backend.services.v1.ElectronicJournalV1Service}).</li>
 * </ul>
 *
 * <h3>⚠️ Règles métier spécifiques</h3>
 * <ul>
 *   <li>Un <strong>Z-rapport</strong> ne peut être généré qu'une fois par jour (vérifié par période).</li>
 *   <li>Un <strong>A-rapport</strong> ne peut être généré qu'une fois par jour.</li>
 *   <li>Le rapport X quotidien utilise la date du dernier Z comme point de départ.</li>
 *   <li>Les rapports sont conservés pour une durée minimale d'<strong>un an</strong> (archivage).</li>
 * </ul>
 *
 * <h3>🧩 Intégration dans le flux SFE</h3>
 * <ul>
 *   <li>Générés par {@link com.afriklonnya.sfe.dev.backend.services.v1.ReportService}.</li>
 *   <li>Exposés via l'API REST {@link com.afriklonnya.sfe.dev.backend.controllers.v1.ReportV1Controller}.</li>
 *   <li>Accessibles pour consultation et vérification par l'administration fiscale.</li>
 * </ul>
 *
 * @see ReportType
 * @see com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportXZContent
 * @see com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportAContent
 * @see com.afriklonnya.sfe.dev.backend.services.v1.ReportService
 * @see com.afriklonnya.sfe.dev.backend.controllers.v1.ReportV1Controller
 * @since 1.0.0
 * @version 1.0
 */
@Entity
@Table(name = "sfe_reports", indexes = {
    @Index(columnList = "taxpayer_id"),
    @Index(columnList = "report_type"),
    @Index(columnList = "generated_at"),
    @Index(columnList = "period_start"),
    @Index(columnList = "period_end")
})
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Report extends IdentifiableEntity {

    /**
     * Contribuable (taxpayer) propriétaire du rapport.
     * Chaque contribuable génère ses propres rapports indépendants.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", nullable = false)
    private Taxpayer taxpayer;

    /**
     * Type de rapport (X_DAILY, X_PERIODIC, Z, A).
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "report_type", nullable = false, length = 20)
    private ReportType reportType;

    /**
     * Date et heure de génération du rapport.
     */
    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;

    /**
     * Date et heure de début de la période couverte par le rapport.
     */
    @Column(name = "period_start", nullable = false)
    private LocalDateTime periodStart;

    /**
     * Date et heure de fin de la période couverte par le rapport.
     */
    @Column(name = "period_end", nullable = false)
    private LocalDateTime periodEnd;

    /**
     * Contenu JSON structuré du rapport.
     * <ul>
     *   <li>Pour X/Z : {@link com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportXZContent}</li>
     *   <li>Pour A   : {@link com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportAContent}</li>
     * </ul>
     * Stocké en JSONB pour PostgreSQL.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "content", columnDefinition = "jsonb")
    private String content;

    /**
     * Numéro séquentiel (pour Z ou A), null pour les rapports X.
     * Incrémenté automatiquement à chaque génération de Z ou A.
     */
    @Column(name = "sequence_number")
    private Integer sequenceNumber;

    /**
     * Hash de sécurité (SHA-256) pour garantir l'intégrité du contenu.
     * Permet de détecter toute altération ultérieure.
     */
    @Column(name = "security_hash", length = 64)
    private String securityHash;

    /**
     * Indique si ce rapport est un Z-rapport de clôture journalière.
     * True uniquement pour les rapports de type Z, false pour les autres.
     */
    @Column(name = "is_daily_closed")
    private boolean dailyClosed;
}
