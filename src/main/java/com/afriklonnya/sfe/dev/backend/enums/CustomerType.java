package com.afriklonnya.sfe.dev.backend.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CustomerType {
    CC("Cash Customer", "[CC] Client comptant", false),
    PM("Legal Entity", "[PM] Personne morale", true),
    PP("Natural Person", "[PP] Personne physique", false),
    PC("Individual Business Owner", "[PC] Personne physique commerçant", true);

    private final String label; // Libellé court pour l'affichage
    private final String description; // Mention légale officielle sur la facture
    private final boolean ifuRequired; // Indique si L'IFU est obligatoire pour ce type de client
}
