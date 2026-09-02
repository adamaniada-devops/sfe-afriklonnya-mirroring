package com.afriklonnya.sfe.dev.backend.dtos;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import com.afriklonnya.sfe.dev.backend.dtos.ItemDTO.ItemResponseDTO;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;

import java.math.BigDecimal;
import java.util.UUID;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class InvoiceLineDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceLineCreateDTO {

        @NotNull
        private UUID invoiceId;

        @NotNull
        @Min(1)
        private Integer lineNumber;

        @NotBlank
        private String itemCode;

        @NotBlank
        private String itemDesignation;

        private ItemType itemType;

        @NotNull
        @PositiveOrZero
        private BigDecimal quantity;

        @NotNull
        @PositiveOrZero
        private BigDecimal unitPriceHT;

        @PositiveOrZero
        private BigDecimal discountAmount;

        private BigDecimal vatRate;
        private BigDecimal specificTax;

        private UUID itemId;

        private Boolean active = true;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceLineResponseDTO extends AbstractAuditingDTO {

        private UUID invoiceId;
        private Integer lineNumber;
        private String itemCode;
        private String itemDesignation;
        private ItemType itemType;
        private BigDecimal quantity;
        private BigDecimal unitPriceHT;
        private BigDecimal discountAmount;
        private BigDecimal vatRate;
        private BigDecimal vatAmount;
        private BigDecimal specificTax;
        private BigDecimal lineAmountHT;
        private BigDecimal lineAmountTTC;
        private ItemResponseDTO item;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceLineUpdateDTO {

        @NotNull
        private UUID id;

        @NotNull
        private Integer version;

        private UUID invoiceId;

        @Min(1)
        private Integer lineNumber;

        private String itemCode;
        private String itemDesignation;
        private ItemType itemType;

        @PositiveOrZero
        private BigDecimal quantity;

        @PositiveOrZero
        private BigDecimal unitPriceHT;

        @PositiveOrZero
        private BigDecimal discountAmount;

        private BigDecimal vatRate;
        private BigDecimal specificTax;

        private UUID itemId;
        private Boolean active;
    }
}
