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
 * Format attendu : section = 4 chiffres, îlot = 3 chiffres, parcelle = 4 chiffres.
 */
@Entity
@Table(name = "sfe_points_of_sale",
       indexes = { @Index(columnList = "taxpayer_id"), @Index(columnList = "pos_code") },
       uniqueConstraints = { @UniqueConstraint(columnNames = {"taxpayer_id", "pos_code"}) })
@SQLDelete(sql = "UPDATE sfe_points_of_sale SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class PointOfSale extends IdentifiableEntity {

    private static final Pattern SECTION_PATTERN = Pattern.compile("^\\d{4}$");
    private static final Pattern BLOCK_PATTERN = Pattern.compile("^\\d{3}$");
    private static final Pattern PLOT_PATTERN = Pattern.compile("^\\d{4}$");

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", nullable = false)
    private Taxpayer taxpayer;

    @Column(name = "pos_code", length = 50, nullable = false)
    private String posCode;

    @Column(length = 150, nullable = false)
    private String name;

    @Column(name = "physical_address", columnDefinition = "TEXT")
    private String physicalAddress;

    @Column(length = 50)
    private String section;

    @Column(name = "block_number", length = 50)
    private String blockNumber; // îlot

    @Column(name = "plot_number", length = 50)
    private String plotNumber;  // parcelle

    @Column(length = 20)
    private String phone;

    @PrePersist
    @PreUpdate
    public void validateAndSanitize() {
        if (taxpayer == null) {
            throw new IllegalStateException("A Point of Sale must be linked to a taxpayer.");
        }

        // 1. Génération automatique du code si vide
        if (this.posCode == null || this.posCode.trim().isEmpty()) {
            this.posCode = generatePosCode(this.name);
        }

        // 2. Validation finale après tentative de génération
        if (this.posCode == null || this.posCode.trim().isEmpty()) {
            throw new IllegalStateException("POS Code could not be generated from name.");
        }

        // 3. Sanitization des champs texte
        this.posCode = sanitize(this.posCode.toUpperCase(), 50);
        this.name = sanitize(this.name, 150);
        this.physicalAddress = sanitize(this.physicalAddress, 1000);
        this.section = sanitize(this.section, 50);
        this.blockNumber = sanitize(this.blockNumber, 50);
        this.plotNumber = sanitize(this.plotNumber, 50);
        this.phone = sanitize(this.phone, 20);

        // 4. Validation du format cadastral (après sanitization)
        validateCadastralReferences();
    }

    /**
     * Valide que section, blockNumber, plotNumber respectent le format exigé.
     */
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

    /**
     * Génère un code PDV à partir du nom.
     * Exemple : "Boutique Centre Ville" -> "BOUTIQUE_CENTRE_VILLE"
     * Si le résultat est vide, utilise un fallback "POS_" + UUID.
     */
    private String generatePosCode(String name) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        String code = name.trim()
                .toUpperCase()
                .replaceAll("[^A-Z0-9]", "_")
                .replaceAll("_+", "_")
                .replaceAll("(^_+)|(_+$)", "");
        if (code.isEmpty()) {
            // Fallback : générer un code unique à partir d'un UUID tronqué
            code = "POS_" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        }
        return code;
    }

    private String sanitize(String input, int maxLength) {
        if (input == null) return null;
        String clean = Jsoup.clean(input.trim(), Safelist.none());
        if (clean.isEmpty()) return null;
        return clean.length() > maxLength ? clean.substring(0, maxLength) : clean;
    }

    /**
     * Retourne l'adresse cadastrale formatée "SSSS LLL PPPP".
     */
    public String getFormattedCadastralAddress() {
        if (section == null || blockNumber == null || plotNumber == null) {
            return null;
        }
        return String.format("%s %s %s", section, blockNumber, plotNumber);
    }
}
