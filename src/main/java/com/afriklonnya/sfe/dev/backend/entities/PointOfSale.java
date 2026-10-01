package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

import java.util.regex.Pattern;

/**
 * Point de Vente (PDV) avec références cadastrales normalisées.
 *
 * <p><b>Format cadastral exigé (spec SFE §3c)</b> : section = 4 chiffres,
 * îlot = 3 chiffres, parcelle = 4 chiffres, restitués sous la forme
 * {@code "SSSS LLL PPPP"} (11 caractères numériques + 2 espaces).</p>
 *
 * <p><b>Multi-PDV</b> : un contribuable peut exploiter plusieurs points de vente.
 * La contrainte d'unicité porte sur le couple {@code (taxpayer_id, pos_code)},
 * pas seulement sur {@code pos_code} — deux contribuables peuvent donc avoir
 * chacun un PDV nommé {@code BOUTIQUE_CENTRALE}.</p>
 */
@Entity
@Table(
    name = "sfe_points_of_sale",
    indexes = {
        @Index(name = "idx_pos_taxpayer", columnList = "taxpayer_id"),
        @Index(name = "idx_pos_code", columnList = "pos_code")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_pos_taxpayer_code",
                          columnNames = {"taxpayer_id", "pos_code"})
    }
)
@SQLDelete(sql = "UPDATE sfe_points_of_sale SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class PointOfSale extends IdentifiableEntity {

    private static final Pattern SECTION_PATTERN = Pattern.compile("^\\d{4}$");
    private static final Pattern BLOCK_PATTERN   = Pattern.compile("^\\d{3}$");
    private static final Pattern PLOT_PATTERN    = Pattern.compile("^\\d{4}$");

    /** Longueur max du code PDV généré automatiquement. */
    private static final int MAX_POS_CODE_LENGTH = 50;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", nullable = false)
    private Taxpayer taxpayer;

    @Column(name = "pos_code", length = 50, nullable = false)
    private String posCode;

    @Column(length = 150, nullable = false)
    private String name;

    @Column(name = "physical_address", columnDefinition = "TEXT")
    private String physicalAddress;

    @Column(length = 4)
    private String section;

    @Column(name = "block_number", length = 3)
    private String blockNumber;

    @Column(name = "plot_number", length = 4)
    private String plotNumber;

    @Column(length = 20)
    private String phone;

    @PrePersist
    @PreUpdate
    public void validateAndSanitize() {
        if (taxpayer == null) {
            throw new IllegalStateException("A Point of Sale must be linked to a taxpayer.");
        }

        // 1. Génération automatique du code si vide
        if (this.posCode == null || this.posCode.isBlank()) {
            this.posCode = generatePosCode(this.name);
        }

        // 2. Validation finale après tentative de génération
        if (this.posCode == null || this.posCode.isBlank()) {
            throw new IllegalStateException("POS Code could not be generated from name.");
        }

        // 3. Sanitization des champs texte
        this.posCode         = sanitize(this.posCode.toUpperCase(), MAX_POS_CODE_LENGTH);
        this.name            = sanitize(this.name, 150);
        this.physicalAddress = sanitize(this.physicalAddress, 1000);
        this.section         = sanitize(this.section, 4);
        this.blockNumber     = sanitize(this.blockNumber, 3);
        this.plotNumber      = sanitize(this.plotNumber, 4);
        this.phone           = sanitize(this.phone, 20);

        // 4. Validation du format cadastral (après sanitization)
        validateCadastralReferences();
    }

    private void validateCadastralReferences() {
        if (this.section != null && !SECTION_PATTERN.matcher(this.section).matches()) {
            throw new IllegalArgumentException("La section doit comporter exactement 4 chiffres.");
        }
        if (this.blockNumber != null && !BLOCK_PATTERN.matcher(this.blockNumber).matches()) {
            throw new IllegalArgumentException("L'îlot (blockNumber) doit comporter exactement 3 chiffres.");
        }
        if (this.plotNumber != null && !PLOT_PATTERN.matcher(this.plotNumber).matches()) {
            throw new IllegalArgumentException("La parcelle (plotNumber) doit comporter exactement 4 chiffres.");
        }
    }

    private String generatePosCode(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String code = name.trim()
                .toUpperCase()
                .replaceAll("[^A-Z0-9]", "_")
                .replaceAll("_+", "_")
                .replaceAll("(^_+)|(_+$)", "");
        if (code.isEmpty()) {
            code = "POS_" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        }
        return code.length() > MAX_POS_CODE_LENGTH
                ? code.substring(0, MAX_POS_CODE_LENGTH)
                : code;
    }

    private String sanitize(String input, int maxLength) {
        if (input == null) return null;
        String clean = Jsoup.clean(input.trim(), Safelist.none());
        if (clean.isEmpty()) return null;
        return clean.length() > maxLength ? clean.substring(0, maxLength) : clean;
    }

    /**
     * Retourne l'adresse cadastrale formatée {@code "SSSS LLL PPPP"} (spec §3c).
     * Renvoie {@code null} si l'un des trois champs est manquant.
     */
    public String getFormattedCadastralAddress() {
        if (section == null || blockNumber == null || plotNumber == null) {
            return null;
        }
        return String.format("%s %s %s", section, blockNumber, plotNumber);
    }

    /**
     * Indique si le PDV possède une adresse cadastrale complète,
     * condition requise pour figurer sur une facture certifiée (spec §3c).
     */
    public boolean hasCompleteCadastralAddress() {
        return section != null && blockNumber != null && plotNumber != null;
    }
}
