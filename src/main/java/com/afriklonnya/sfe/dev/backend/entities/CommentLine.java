/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-08-31 12:23:33
 * @LastEditTime: 2026-10-11 14:14:29
 * @LastEditors: NIADA Adama
 * @Description: 
 */
package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.fasterxml.jackson.annotation.JsonBackReference;   // ⭐ AJOUT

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

    // ⭐ AJOUT : @JsonBackReference("invoice-comments") — doit correspondre au
    // @JsonManagedReference("invoice-comments") côté Invoice.comments.
    @JsonBackReference("invoice-comments")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id")
    private Invoice invoice;
}
