package com.sni.bokaticowork.security.admin.user.model;


import com.sni.bokaticowork.core.annotation.IdGeneration;
import com.sni.bokaticowork.security.admin.role.model.RoleUser;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.time.LocalDateTime;
import java.util.Set;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Data
@Entity
@Table(name = "users")
@SQLDelete(sql = "UPDATE users SET deleted = true WHERE id = ?")
@SQLRestriction("deleted = false")
public class Users {

    @Id
    @IdGeneration
    @Column(name = "id")
    private long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private String userId;

    @Column(name = "email", nullable = false, unique = true)
    private String email;

    @Column(name = "firstname", length = 255)
    private String firstname;

    @Column(name = "lastname", length = 255)
    private String lastname;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "last_login")
    private LocalDateTime lastLogin;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Builder.Default
    @Column(name = "deleted")
    private boolean deleted = Boolean.FALSE;

    @Column(name = "is_account_expired")
    private Boolean isAccountExpired;

    @Column(name = "is_account_locked")
    private Boolean isAccountLocked;

    @Column(name = "is_account_enabled")
    private Boolean isAccountEnabled;

    @Column(name = "failed_login_attempts")
    private Integer failedLoginAttempts;

    /** Fin du verrouillage apres trop d'echecs (lot A2) ; vide : jusqu'au deverrouillage manuel. */
    @Column(name = "locked_until")
    private java.time.Instant lockedUntil;

    /** Mot de passe defini par un administrateur (05/12/2026) : a changer avant toute autre action. */
    @Column(name = "must_change_password", nullable = false)
    @Builder.Default
    private Boolean mustChangePassword = false;

    /** Verrou en vigueur : pose, et sans fin ou pas encore echu. */
    public boolean lockActive() {
        return Boolean.TRUE.equals(isAccountLocked) && (lockedUntil == null || lockedUntil.isAfter(java.time.Instant.now()));
    }

    @Column(name = "pending_email", length = 250)
    private String pendingEmail;

    /**
     * Quand l'adresse a ete verifiee · nul tant qu'elle ne l'est pas.
     *
     * <p>Un fait date, pas une deduction. L'espace client en deduisait autrefois l'etat depuis le
     * verrouillage du compte, ce qui etait vrai pour tout le monde des l'inscription.</p>
     */
    @Column(name = "email_verified_at")
    private java.time.Instant emailVerifiedAt;

    /** OTT_VERIFICATION si le titulaire a saisi son code · sinon l'administrateur qui s'en est porte garant. */
    @Column(name = "email_verified_by", length = 120)
    private String emailVerifiedBy;

    public boolean emailVerified() {
        return emailVerifiedAt != null;
    }

    @OneToMany(mappedBy = "users", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<RoleUser> roleUsers;

    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }
}
