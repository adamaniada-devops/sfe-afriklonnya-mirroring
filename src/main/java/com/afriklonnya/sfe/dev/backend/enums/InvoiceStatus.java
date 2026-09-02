package com.afriklonnya.sfe.dev.backend.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Statuts possibles d'une facture dans le workflow SFE.
 */
@Getter
@RequiredArgsConstructor
public enum InvoiceStatus {

    /** Facture en cours de création, pas encore prête pour certification */
    DRAFT("Brouillon", "Facture en cours d'édition, non encore soumise au MCF"),

    /** Facture prête à être signée par le MCF (en attente de communication) */
    PENDING_SIGNATURE("En attente de signature", "Données envoyées au MCF, en attente des éléments de sécurité"),

    /** Facture certifiée avec succès par le MCF, prête à imprimer */
    CERTIFIED("Certifiée", "Facture certifiée par le MCF, éléments de sécurité reçus"),

    /** Facture synchronisée avec le serveur central (cloud) après certification */
    SYNCHRONIZED("Synchronisée", "Facture transmise au serveur central et archivée"),

    /** Facture annulée (après certification, avec une facture d'avoir) */
    CANCELLED("Annulée", "Facture annulée via une procédure d'avoir");

    private final String label;       // Libellé pour l'interface utilisateur
    private final String description; // Description fonctionnelle
}
