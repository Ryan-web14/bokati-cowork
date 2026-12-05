package com.sni.bokaticowork.security.authentication.model;


import com.sni.bokaticowork.core.annotation.IdGeneration;
import com.sni.bokaticowork.security.admin.user.model.Users;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Data
@Entity
@Table(name = "one_time_token")
public class OneTimeToken {

    @Id
    @IdGeneration
    @Column(name = "id")
    private Long id;

    /**
     * Empreinte du code (05/12/2026, lot S0-ter) : HMAC du code et du compte, jamais le code en clair.
     * Le code n'existe en clair que dans le courriel envoye au titulaire.
     */
    @Column(name = "token")
    private String token;

    /**
     * Code chiffre (AES-256-GCM), pour l'affichage controle au support : motif obligatoire, droit
     * SECURITY:REVEAL_CODE, trace et alerte. Jamais renvoye par une liste.
     */
    @jakarta.persistence.Convert(converter = com.sni.bokaticowork.core.crypto.EncryptedTextConverter.class)
    @Column(name = "code_encrypted", columnDefinition = "text")
    private String codeEncrypted;

    /** Essais faux sur ce code ; au-dela du maximum, le code est invalide. */
    @Column(name = "attempts", nullable = false)
    @lombok.Builder.Default
    private int attempts = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "one_time_token_user_fk"))
    private Users users;

    @Column(name = "is_used")
    private boolean isUsed;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "expired_at")
    private Instant expiredAt;

    @Column(name = "expiration")
    private Long expiration;

}
