// CommentLine.java
package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;

@Entity
@Table(name = "sfe_comment_lines")
@SQLDelete(sql = "UPDATE sfe_comment_lines SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter 
@Setter
@NoArgsConstructor 
@AllArgsConstructor
@SuperBuilder
public class CommentLine extends IdentifiableEntity {

    /** Code de la ligne (ex: A, B, C...) */
    @Column(length = 1, nullable = false)
    private String code;

    /** Étiquette (ex: "Réf. exo.") */
    @Column(nullable = false)
    private String label;

    /** Contenu du commentaire */
    @Column(length = 500)
    private String content;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id")
    private Invoice invoice;
}
