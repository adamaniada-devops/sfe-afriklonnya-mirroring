package com.afriklonnya.sfe.dev.backend.dtos.commentline;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CommentLineCreateDTO {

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
