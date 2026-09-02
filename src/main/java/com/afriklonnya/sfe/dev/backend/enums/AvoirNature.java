package com.afriklonnya.sfe.dev.backend.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Nature de la facture d’avoir, conforme au tableau officiel "Nature de facture d’avoir".
 */
@Getter
@RequiredArgsConstructor
public enum AvoirNature {

    /** Correction d’une facture précédente */
    COR("Correction", "Correction", "Correction"),

    /** Annulation d’une transaction sans paiement ni fourniture effective */
    RAN("Annulation", "Annulation", "Annulation de transaction sans paiement/fourniture des biens/services"),

    /** Avoir suite à une reprise de biens ou services après paiement */
    RAM("Avoir - reprise", "Avoir suite reprise", "Correction/annulation de transaction après paiement/fourniture des biens/services"),

    /** Remise, ristourne, rabais commercial */
    RRR("Remise, ristourne, rabais", "RRR", "Remise, ristourne, rabais");

    private final String label;            // Libellé affiché dans l'interface
    private final String invoiceMention;   // Mention obligatoire sur la facture (colonne du tableau officiel)
    private final String description;      // Description fonctionnelle
}
