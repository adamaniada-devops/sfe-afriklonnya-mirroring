package com.afriklonnya.sfe.dev.backend.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "sfe_taxpayer_logos")
@Getter
@Setter
@NoArgsConstructor
public class TaxpayerLogo {

    @Id
    @Column(name = "taxpayer_id")
    private UUID taxpayerId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "taxpayer_id")
    private Taxpayer taxpayer;

    @Column(name = "image_data", nullable = false, columnDefinition = "bytea")
    private byte[] imageData;
}
