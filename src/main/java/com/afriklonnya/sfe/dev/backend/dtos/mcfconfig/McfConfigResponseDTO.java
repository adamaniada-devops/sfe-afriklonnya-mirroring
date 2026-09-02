package com.afriklonnya.sfe.dev.backend.dtos.mcfconfig;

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
public class McfConfigResponseDTO extends AbstractAuditingDTO {

    private String mode;
    private String serialPortName;
    private Integer serialBaudRate;
    private Integer serialDataBits;
    private Integer serialStopBits;
    private String serialParity;
    private String networkHost;
    private Integer networkPort;
    private Integer networkTimeoutMs;
    private UUID taxpayerId;        // ID du contribuable associé
    private String taxpayerName;    // Optionnel : nom du contribuable pour affichage
}
