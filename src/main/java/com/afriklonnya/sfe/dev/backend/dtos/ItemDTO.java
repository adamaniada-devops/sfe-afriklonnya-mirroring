package com.afriklonnya.sfe.dev.backend.dtos;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import com.afriklonnya.sfe.dev.backend.dtos.TaxGroupDTO.TaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;

import java.math.BigDecimal;
import java.util.UUID;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ItemDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ItemCreateDTO {

        @NotBlank
        @Size(max = 50)
        private String itemCode;

        @NotBlank
        @Size(max = 255)
        private String designation;

        @NotNull
        private ItemType itemType;

        @Size(max = 20)
        private String unitOfMeasure;

        @NotNull
        @PositiveOrZero
        private BigDecimal unitPriceHT;

        private UUID defaultTaxGroupId;

        @PositiveOrZero
        private BigDecimal defaultSpecificTax;

        @PositiveOrZero
        private BigDecimal stockQuantity = BigDecimal.ZERO;

        private Boolean active = true;

        @NotNull(message = "Le contribuable est obligatoire")
        private UUID taxpayerId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ItemResponseDTO extends AbstractAuditingDTO {

        private String itemCode;
        private String designation;
        private ItemType itemType;
        private String unitOfMeasure;
        private BigDecimal unitPriceHT;
        private TaxGroupResponseDTO defaultTaxGroup;
        private BigDecimal defaultSpecificTax;
        private BigDecimal stockQuantity;
        private UUID taxpayerId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ItemUpdateDTO {

        @NotNull
        private UUID id;

        @NotNull
        private Integer version;

        @Size(max = 50)
        private String itemCode;

        @Size(max = 255)
        private String designation;

        private ItemType itemType;

        @Size(max = 20)
        private String unitOfMeasure;

        @PositiveOrZero
        private BigDecimal unitPriceHT;

        private UUID defaultTaxGroupId;

        @PositiveOrZero
        private BigDecimal defaultSpecificTax;

        @PositiveOrZero
        private BigDecimal stockQuantity;

        private Boolean active;

        private UUID taxpayerId;
    }
}
