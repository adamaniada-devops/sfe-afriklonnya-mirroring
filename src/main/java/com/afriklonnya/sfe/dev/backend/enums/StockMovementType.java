package com.afriklonnya.sfe.dev.backend.enums;

public enum StockMovementType {
    IN,        // Entrée (réapprovisionnement, achat fournisseur)
    OUT,       // Sortie (vente)
    RETURN,    // Retour (annulation de vente, avoir client)
    ADJUST     // Ajustement (inventaire physique, correction manuelle)
}
