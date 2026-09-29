package com.afriklonnya.sfe.dev.backend.dtos.mcfconfig;

import com.afriklonnya.sfe.dev.backend.dtos.AbstractAuditingDTO;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class McfConfigResponseDTO extends AbstractAuditingDTO {

    /**
     * Identifiant de la configuration. Utilisé pour la comparaison (equals/hashCode).
     */
    @EqualsAndHashCode.Include
    private UUID id;

    private String mode;
    private String serialPortName;
    private Integer serialBaudRate;
    private Integer serialDataBits;
    private Integer serialStopBits;
    private String serialParity;
    private String networkHost;
    private Integer networkPort;
    private Integer networkTimeoutMs;
    private UUID taxpayerId;
    private String taxpayerName;
}
