package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class CommentLineDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CommentLineCreateDTO {   // ✅ static ajouté

        @NotBlank(message = "Le code est obligatoire")
        @Size(min = 1, max = 1, message = "Le code doit être un seul caractère")
        private String code;

        @NotBlank(message = "L'étiquette est obligatoire")
        private String label;

        @Size(max = 500, message = "Le contenu ne peut pas dépasser 500 caractères")
        private String content;

        // Optionnel : on peut associer le commentaire à une facture dès la création
        private UUID invoiceId;

        private Boolean active = true;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CommentLineResponseDTO extends AbstractAuditingDTO {   // ✅ static ajouté

        private String code;
        private String label;
        private String content;
        private UUID invoiceId;  // ID de la facture associée (si existante)
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CommentLineUpdateDTO {   // ✅ static ajouté

        @NotNull(message = "L'ID est requis pour la mise à jour")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        @Size(min = 1, max = 1, message = "Le code doit être un seul caractère")
        private String code;

        private String label;

        @Size(max = 500, message = "Le contenu ne peut pas dépasser 500 caractères")
        private String content;

        private UUID invoiceId;

        private Boolean active;
    }
}
