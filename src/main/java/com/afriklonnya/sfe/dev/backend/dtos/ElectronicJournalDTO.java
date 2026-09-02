package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.AccessLevel;

import java.time.Instant;
import java.util.UUID;

/**
 * DTOs pour le journal électronique (ElectronicJournal).
 * Contient également le contexte d'événement (EventContext) utilisé pour l'écriture.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE) // Empêche l'instanciation de la classe utilitaire
public class ElectronicJournalDTO {

    /**
     * Contexte d'un événement à journaliser.
     * Utilisé par le service de journalisation pour construire une entrée.
     * Les champs sont finals pour garantir l'immutabilité.
     */
    @Getter
    @Builder
    @AllArgsConstructor
    public static class EventContext {
        private final String userId;
        private final String eventType;
        private final String entityType;
        private final UUID entityId;
        private final Object snapshot;
        private final String invoiceNumber;
        private final String securityHash;
        private final String sourceIp;
        private final String additionalInfo;
    }

    /**
     * Réponse standard pour la consultation du journal.
     * N'inclut pas le dataSnapshot (volumineux) par défaut.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ElectronicJournalResponseDTO extends AbstractAuditingDTO {
        private UUID id;
        private Instant eventTimestamp;
        private String userId;
        private String eventType;
        private String entityType;
        private UUID entityId;
        private String invoiceNumber;
        private String securityHash;
        private String sourceIp;
        private String additionalInfo;
        private String previousHash;
        private String currentHash;
    }

    /**
     * Réponse détaillée incluant le contenu complet (dataSnapshot).
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ElectronicJournalDetailDTO extends ElectronicJournalResponseDTO {
        @Size(max = Integer.MAX_VALUE)
        private String dataSnapshot;
    }
}
