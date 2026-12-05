package com.sni.bokaticowork.core.communication.mailService.model;

import com.sni.bokaticowork.core.annotation.IdGeneration;
import com.sni.bokaticowork.core.communication.mailService.enums.EmailDeliveryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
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
@Table(name = "email_delivery_log", indexes = {
        @Index(name = "idx_email_delivery_number", columnList = "email_number"),
        @Index(name = "idx_email_delivery_status", columnList = "status,created_at"),
        @Index(name = "idx_email_delivery_recipient", columnList = "recipient_email"),
        @Index(name = "idx_email_delivery_related", columnList = "related_type,related_code")
})
public class EmailDeliveryLog {

    @Id
    @IdGeneration
    @Column(name = "id")
    private Long id;

    @Column(name = "email_number", nullable = false, unique = true, length = 100)
    private String emailNumber;

    @Column(name = "provider", nullable = false, length = 60)
    private String provider;

    @Column(name = "from_email")
    private String fromEmail;

    @Column(name = "recipient_email", nullable = false)
    private String recipientEmail;

    @Column(name = "subject")
    private String subject;

    @Column(name = "body_type", nullable = false, length = 20)
    private String bodyType;

    /** Chiffre au repos (05/12/2026) ; efface apres l'envoi d'un courriel de code ou de lien. */
    @jakarta.persistence.Convert(converter = com.sni.bokaticowork.core.crypto.EncryptedTextConverter.class)
    @Column(name = "body_content", columnDefinition = "text")
    private String bodyContent;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private EmailDeliveryStatus status = EmailDeliveryStatus.QUEUED;

    @Column(name = "attempts", nullable = false)
    @Builder.Default
    private Integer attempts = 0;

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    @Column(name = "related_type", length = 80)
    private String relatedType;

    @Column(name = "related_code", length = 120)
    private String relatedCode;

    /**
     * Hash of the logical email (recipient, subject, business reference) plus a time bucket.
     * Null disables deduplication for this row · used by admin-triggered resends, which must
     * always ship. Backed by a partial unique index, so a concurrent insert of the same
     * logical email fails instead of producing a second send.
     */
    @Column(name = "dedup_key", length = 120)
    private String dedupKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "failed_at")
    private Instant failedAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
        if (status == null) {
            status = EmailDeliveryStatus.QUEUED;
        }
        if (attempts == null) {
            attempts = 0;
        }
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}
