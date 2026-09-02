package com.afriklonnya.sfe.dev.backend.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PriceMode {
    HT("Hors Taxe", "Prix unitaire saisi hors taxe"),
    TTC("Toutes Taxes Comprises", "Prix unitaire saisi toutes taxes comprises");

    private final String label;
    private final String description;
}
