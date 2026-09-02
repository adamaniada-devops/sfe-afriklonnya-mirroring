package com.afriklonnya.sfe.dev.backend.entities.embeddables;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDateTime;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SecurityElements implements Serializable {
    private static final long serialVersionUID = 1L;

    @Column(name = "sec_code_secef")
    private String codeSecef;

    @Column(name = "sec_identifiant_machine")
    private String identifiantMachine;

    @Column(name = "sec_compteurs")
    private String compteurs;

    @Column(name = "sec_date_heure_mcf")
    private LocalDateTime dateHeureMcf;

    @Column(name = "sec_qr_code", length = 500)
    private String qrCode;
}
