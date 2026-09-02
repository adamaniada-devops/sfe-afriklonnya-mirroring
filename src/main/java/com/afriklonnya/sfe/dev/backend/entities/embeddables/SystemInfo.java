package com.afriklonnya.sfe.dev.backend.entities.embeddables;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SystemInfo implements Serializable {
    private static final long serialVersionUID = 1L;

    @Column(name = "sys_isf")
    private String isf;

    @Column(name = "sys_nim_mcf")
    private String nimMcf;

    @Column(name = "sys_version_sfe")
    private String versionSfe;

    @Column(name = "sys_id_transaction_locale")
    private String idTransactionLocale;
}
