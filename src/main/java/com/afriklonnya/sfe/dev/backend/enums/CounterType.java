package com.afriklonnya.sfe.dev.backend.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Types de compteurs conformes aux spécifications DGI.
 * CPIT = compteur par type de facture
 * FDOC = compteur total des transactions
 * ITL = étiquette du type de facture
 */
@Getter
@RequiredArgsConstructor
public enum CounterType {
    // Compteurs de transactions (FDOC)
    TOTAL_TRANSACTIONS("FDOC", "Compteur total des transactions"),
    
    // Compteurs par type de facture (CPIT)
    FV("FV", "Facture de vente"),
    FT("FT", "Facture d'acompte ou d'avance"),
    FA("FA", "Facture d'avoir"),
    EV("EV", "Facture de vente à l'exportation"),
    ET("ET", "Facture d'acompte à l'exportation"),
    EA("EA", "Facture d'avoir à l'exportation"),
    
    // Compteurs de rapports (pour clôtures)
    Z_REPORT("Z", "Z-rapport"),
    A_REPORT("A", "A-rapport");

    private final String code;
    private final String description;

    /**
     * Retourne l'étiquette ITL pour le type de facture.
     * Pour les compteurs de type facture, l'ITL est le code (FV, FT, etc.)
     * Pour les autres, retourne le code.
     */
    public String getItl() {
        return this.code;
    }

    /**
     * Détermine si ce type de compteur est un compteur de facture (CPIT).
     */
    public boolean isInvoiceCounter() {
        return this == FV || this == FT || this == FA || this == EV || this == ET || this == EA;
    }
}
