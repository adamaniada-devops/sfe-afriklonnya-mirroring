package com.afriklonnya.sfe.dev.backend.entities;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;

@Entity
@Table(name = "sfe_mcf_configs")
@SQLDelete(sql = "UPDATE sfe_mcf_configs SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class McfConfig extends IdentifiableEntity {

    @Column(nullable = false)
    private String mode; // "serial" ou "network"

    // Paramètres série
    private String serialPortName;
    private Integer serialBaudRate;
    private Integer serialDataBits;
    private Integer serialStopBits;
    private String serialParity;

    // Paramètres réseau
    private String networkHost;
    private Integer networkPort;
    private Integer networkTimeoutMs;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id", referencedColumnName = "id", nullable = false, unique = true)
    private Taxpayer taxpayer;

    @PrePersist
    @PreUpdate
    public void sanitizeInput() {
        if (mode != null) {
            mode = Jsoup.clean(mode.trim(), Safelist.none()).toUpperCase();
        }
        if (serialPortName != null) {
            serialPortName = Jsoup.clean(serialPortName.trim(), Safelist.none());
            serialPortName = serialPortName.length() > 255 ? serialPortName.substring(0, 255) : serialPortName;
        }
        if (networkHost != null) {
            networkHost = Jsoup.clean(networkHost.trim(), Safelist.none());
            networkHost = networkHost.length() > 255 ? networkHost.substring(0, 255) : networkHost;
        }
        if (serialParity != null) {
            serialParity = Jsoup.clean(serialParity.trim(), Safelist.none());
            serialParity = serialParity.length() > 10 ? serialParity.substring(0, 10) : serialParity;
        }
        // Les champs numériques n'ont pas besoin de nettoyage XSS
    }
}
