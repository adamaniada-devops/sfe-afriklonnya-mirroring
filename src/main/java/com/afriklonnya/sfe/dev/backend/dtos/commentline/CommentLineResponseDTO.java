package com.afriklonnya.sfe.dev.backend.dtos.commentline;

import com.afriklonnya.sfe.dev.backend.dtos.AbstractAuditingDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CommentLineResponseDTO extends AbstractAuditingDTO {

    private String code;
    private String label;
    private String content;
    private UUID invoiceId;  // ID de la facture associée (si existante)
}
