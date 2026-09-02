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
@Table(name = "sfe_users", indexes = {
    @Index(columnList = "username"),
    @Index(columnList = "email"),
    @Index(columnList = "phone"),
    @Index(columnList = "firstName"),
    @Index(columnList = "lastName")
})
@SQLDelete(sql = "UPDATE sfe_users SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class User extends IdentifiableEntity {

    @Column(length = 50, unique = true)
    private String username;

    @Column(length = 100, unique = true)
    private String email;

    @Column(length = 20, unique = true)
    private String phone;

    @Column(length = 100, nullable = false)
    private String firstName;

    @Column(length = 100, nullable = false)
    private String lastName;

    @Column(length = 255, nullable = false)
    private String password;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", referencedColumnName = "id", nullable = true)
    private Profile profile;

    @PrePersist
    @PreUpdate
    public void validateAndSanitize() {
        // 1. Validation : firstName et lastName obligatoires
        if (firstName == null || firstName.isBlank()) {
            throw new IllegalStateException("Le prénom est obligatoire.");
        }
        if (lastName == null || lastName.isBlank()) {
            throw new IllegalStateException("Le nom est obligatoire.");
        }

        // 2. Sanitization du firstName
        String cleanFirstName = Jsoup.clean(firstName.trim(), Safelist.none()).trim();
        if (cleanFirstName.isEmpty()) {
            throw new IllegalStateException("Le prénom ne peut pas être vide après nettoyage.");
        }
        this.firstName = cleanFirstName.length() > 100 ? cleanFirstName.substring(0, 100) : cleanFirstName;

        // 3. Sanitization du lastName
        String cleanLastName = Jsoup.clean(lastName.trim(), Safelist.none()).trim();
        if (cleanLastName.isEmpty()) {
            throw new IllegalStateException("Le nom ne peut pas être vide après nettoyage.");
        }
        this.lastName = cleanLastName.length() > 100 ? cleanLastName.substring(0, 100) : cleanLastName;

        // 4. Validation règle métier : au moins un identifiant (username, email ou phone)
        if ((username == null || username.isBlank()) &&
            (email == null || email.isBlank()) &&
            (phone == null || phone.isBlank())) {
            throw new IllegalStateException("Au moins un identifiant (username, email ou phone) doit être fourni.");
        }

        // 5. Sanitization des identifiants
        if (username != null) {
            String clean = Jsoup.clean(username.trim(), Safelist.none()).trim();
            this.username = clean.isEmpty() ? null : (clean.length() > 50 ? clean.substring(0, 50) : clean);
        }
        if (email != null) {
            String clean = Jsoup.clean(email.trim().toLowerCase(), Safelist.none());
            this.email = clean.isEmpty() ? null : (clean.length() > 100 ? clean.substring(0, 100) : clean);
        }
        if (phone != null) {
            String clean = Jsoup.clean(phone.trim(), Safelist.none());
            this.phone = clean.isEmpty() ? null : (clean.length() > 20 ? clean.substring(0, 20) : clean);
        }
    }
}
