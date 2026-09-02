package com.afriklonnya.sfe.dev.backend.dtos.commentline;

import jakarta.validation.constraints.NotNull;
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
public class CommentLineUpdateDTO {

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
