package com.afriklonnya.sfe.dev.backend.dtos;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import com.afriklonnya.sfe.dev.backend.dtos.CustomerDTO.CustomerResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceLineDTO.InvoiceLineResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.InvoiceLineDTO.InvoiceLineUpdateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.PointOfSaleDTO.PointOfSaleResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.TaxGroupDTO.TaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.TaxpayerDTO.TaxpayerResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.WithholdingTaxGroupDTO.WithholdingTaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.entities.embeddables.SecurityElements;
import com.afriklonnya.sfe.dev.backend.entities.embeddables.SystemInfo;
import com.afriklonnya.sfe.dev.backend.enums.AvoirNature;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceApprovalStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceStatus;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.ItemType;
import com.afriklonnya.sfe.dev.backend.enums.PaymentMode;
import com.afriklonnya.sfe.dev.backend.enums.PriceMode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class InvoiceDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceCreateDTO {

        @NotNull(message = "L'année est obligatoire")
        private Integer year;

        @NotNull(message = "Le type de facture est obligatoire")
        private InvoiceType invoiceType;

        @NotNull(message = "Le mode de prix est obligatoire")
        private PriceMode priceMode;

        private boolean duplicate = false;
        private LocalDateTime issueDateTime;

        @NotNull(message = "L'ID du client est obligatoire")
        private UUID customerId;

        private UUID taxGroupId;

        /** Optionnel : null = aucun précompte PSVB sur la facture. */
        private UUID psvbGroupId;

        private BigDecimal totalHT;
        private BigDecimal totalVAT;
        private BigDecimal totalTTC;
        private BigDecimal timbreQuittance;
        private String totalAmountInWords;

        private String originalInvoiceNumber;
        private AvoirNature avoirNature;

        /** Optionnel. Obligatoire en pratique pour les lignes des groupes E, F, G. */
        @Size(max = 100, message = "La référence du certificat ne peut dépasser 100 caractères")
        private String exemptionCertificateReference;

        @Valid
        private List<InvoiceLineCreateDTOInInvoiceDTO> lines = new ArrayList<>();

        @Valid
        private List<InvoicePaymentCreateDTO> payments = new ArrayList<>();

        @Valid
        private List<InvoiceCommentLineCreateDTO> comments = new ArrayList<>();
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceResponseDTO extends AbstractAuditingDTO {

        private String invoiceNumber;
        private Integer year;
        private InvoiceType invoiceType;
        private boolean duplicate;
        private LocalDateTime issueDateTime;
        private String operatorName;
        private PriceMode priceMode;

        private TaxpayerResponseDTO taxpayer;
        private PointOfSaleResponseDTO pointOfSale;
        private CustomerResponseDTO customer;

        private TaxGroupResponseDTO taxGroup;
        private WithholdingTaxGroupResponseDTO psvbGroup;
        private BigDecimal psvbAmount;

        private BigDecimal totalHT;
        private BigDecimal totalVAT;
        private BigDecimal totalTTC;
        private BigDecimal timbreQuittance;
        private String totalAmountInWords;

        private SecurityElements securityElements;
        private SystemInfo systemInfo;

        private String originalInvoiceNumber;
        private AvoirNature avoirNature;
        private String exemptionCertificateReference;

        private InvoiceStatus status;

        private InvoiceApprovalStatus approvalStatus;
        private String initiatedBy;
        private Instant initiatedAt;
        private String validatedBy;
        private Instant validatedAt;
        private String rejectedBy;
        private Instant rejectedAt;
        private String rejectionReason;
        private String certifiedBy;

        private List<InvoiceLineResponseDTO> lines;
        private List<InvoicePaymentResponseDTO> payments;
        private List<InvoiceCommentLineResponseDTO> comments;
    }

    /** Corps de la demande de rejet par le checker. */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceRejectDTO {

        @NotBlank(message = "Le motif du rejet est obligatoire")
        @Size(max = 500, message = "Le motif du rejet ne peut dépasser 500 caractères")
        private String reason;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceUpdateDTO {

        @NotNull(message = "L'ID est requis")
        private UUID id;

        @NotNull(message = "La version est requise")
        private Integer version;

        private Integer year;
        private InvoiceType invoiceType;
        private Boolean duplicate;
        private LocalDateTime issueDateTime;
        private String operatorName;
        private UUID taxpayerId;
        private UUID pointOfSaleId;
        private UUID customerId;
        private UUID taxGroupId;
        private UUID psvbGroupId;
        private BigDecimal totalHT;
        private BigDecimal totalVAT;
        private BigDecimal totalTTC;
        private BigDecimal timbreQuittance;
        private String totalAmountInWords;
        private String originalInvoiceNumber;
        private AvoirNature avoirNature;
        private String exemptionCertificateReference;
        private InvoiceStatus status;
        private PriceMode priceMode;

        // null = lignes inchangées ; liste fournie = remplacement complet des lignes
        @Valid
        private List<InvoiceLineUpdateDTO> lines;

        @Valid
        private List<InvoicePaymentCreateDTO> payments = new ArrayList<>();

        @Valid
        private List<InvoiceCommentLineCreateDTO> comments = new ArrayList<>();

        private Boolean active;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceLineCreateDTOInInvoiceDTO {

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
    public static class InvoiceCommentLineCreateDTO {

        @NotBlank(message = "Le code est obligatoire")
        @Size(min = 1, max = 1, message = "Le code doit être un seul caractère")
        private String code;

        @NotBlank(message = "L'étiquette est obligatoire")
        private String label;

        @Size(max = 500, message = "Le contenu ne peut pas dépasser 500 caractères")
        private String content;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceCommentLineResponseDTO extends AbstractAuditingDTO {

        private String code;
        private String label;
        private String content;
        private UUID invoiceId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoicePaymentCreateDTO {

        @NotNull(message = "Le mode de paiement est obligatoire")
        private PaymentMode paymentMode;

        @NotNull(message = "Le montant est obligatoire")
        @Positive(message = "Le montant doit être strictement positif")
        private BigDecimal amount;

        @Size(max = 100, message = "La référence ne peut pas dépasser 100 caractères")
        private String reference;

        @Size(max = 100, message = "La banque ne peut pas dépasser 100 caractères")
        private String bank;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoicePaymentResponseDTO extends AbstractAuditingDTO {

        private PaymentMode paymentMode;
        private BigDecimal amount;
        private String reference;
        private String bank;
        private UUID invoiceId;
    }
}
