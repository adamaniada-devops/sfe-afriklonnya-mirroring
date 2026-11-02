package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Entrée d'un tableau de paramétrage SFE (spec §2.35, annexe « Tableaux de paramétrage »).
 *
 * <p>Les codes sont fixés par l'annexe officielle (types de client, types d'article, natures d'avoir,
 * lignes de commentaire). Le libellé et l'état actif/inactif sont configurables : une entrée inactive
 * n'est plus admise sur les factures.</p>
 */
@Entity
@Table(name = "sfe_parameter_entries", uniqueConstraints = {
        @jakarta.persistence.UniqueConstraint(columnNames = {"table_code", "entry_code"})
})
@Getter
@Setter
@NoArgsConstructor
public class ParameterTableEntry extends IdentifiableEntity {

    @Column(name = "table_code", nullable = false, length = 40)
    private String tableCode;

    @Column(name = "entry_code", nullable = false, length = 20)
    private String entryCode;

    @Column(name = "label", nullable = false, length = 200)
    private String label;

    @Column(name = "mention", length = 200)
    private String mention;

    @Column(name = "active", nullable = false)
    private boolean active;
}
