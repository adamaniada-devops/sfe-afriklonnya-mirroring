// InvoiceType.java
package com.afriklonnya.sfe.dev.backend.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum InvoiceType {
    FV("Facture de vente", "FV"),
    FT("Facture d'acompte ou d'avance", "FT"),
    FA("Facture d'avoir", "FA"),
    EV("Facture de vente à l'exportation", "EV"),
    ET("Facture d'acompte à l'exportation", "ET"),
    EA("Facture d'avoir à l'exportation", "EA");

    private final String description;
    private final String code;
}
