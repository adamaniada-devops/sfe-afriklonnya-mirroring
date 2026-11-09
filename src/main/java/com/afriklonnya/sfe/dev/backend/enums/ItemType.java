package com.afriklonnya.sfe.dev.backend.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ItemType {
    LOCBIE("Local Good", "Livraison de biens au niveau local", "[LOCBIE]"),
    LOCSER("Local Service", "Prestation de services au niveau local", "[LOCSER]"),
    IMPBIE("Imported Good", "Importation de biens", "[IMPBIE]"),
    IMPSERV("Imported Service", "Importation de services", "[IMPSER]");

    private final String label;            // Libellé pour l'interface
    private final String description;      // Description détaillée
    private final String invoiceMention;   // La mention obligatoire sur la facture (ex: [LOCBIE])
}
