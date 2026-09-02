package com.afriklonnya.sfe.dev.backend.dtos;

import com.afriklonnya.sfe.dev.backend.enums.StockMovementType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class StockMovementDTO {

    // =============== CREATE DTO ===============
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StockMovementCreateDTO {

        @NotNull(message = "L'ID de l'article est obligatoire")
        private UUID itemId;

        @NotNull(message = "Le type de mouvement est obligatoire")
        private StockMovementType movementType;

        @NotNull(message = "La quantité est obligatoire")
        private BigDecimal quantity;

        @Size(max = 50)
        private String reference;

        @Size(max = 255)
        private String note;

        private Boolean isAbsolute; // Si true, quantity est la nouvelle quantité absolue (utile pour ADJUST)
    }

    // =============== UPDATE DTO ===============
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StockMovementUpdateDTO {

        @NotNull(message = "L'ID est requis")
        private UUID id;

        @NotNull(message = "La version est requise")
        private Integer version;

        @Size(max = 255)
        private String note;

        private Boolean active;
    }

    // =============== RESPONSE DTO ===============
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StockMovementResponseDTO extends AbstractAuditingDTO {

        private UUID itemId;
        private String itemCode;
        private String itemDesignation;
        private StockMovementType movementType;
        private BigDecimal quantity;    // Variation (positive = entrée, négative = sortie)
        private BigDecimal stockAfter;  // Stock après mouvement
        private String reference;
        private String note;
    }
}
