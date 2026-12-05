package com.sni.bokaticowork.security.threat;

import com.sni.bokaticowork.core.annotation.IdGeneration;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Adresse IP ou plage bloquee (lot S4a). Levee ou echue, la ligne reste comme historique. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "security_ip_block")
public class IpBlock {

    @Id
    @IdGeneration
    @Column(name = "id")
    private Long id;

    /** Adresse IP (v4 ou v6) ou plage CIDR. */
    @Column(name = "address", nullable = false, length = 64)
    private String address;

    /** AUTO (score d'attaque) ou MANUAL. */
    @Column(name = "source", nullable = false, length = 10)
    private String source;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "score")
    private Integer score;

    /** Rang de la recidive : 1 pour un premier blocage automatique (duree croissante). */
    @Column(name = "offense_rank", nullable = false)
    private Integer offenseRank;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by", length = 250)
    private String createdBy;

    /** Fin du blocage ; vide : jusqu'a levee manuelle. */
    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "lifted_at")
    private Instant liftedAt;

    @Column(name = "lifted_by", length = 250)
    private String liftedBy;

    @Column(name = "lift_reason", length = 500)
    private String liftReason;

    @Column(name = "hit_count", nullable = false)
    private Long hitCount;

    @Column(name = "last_hit_at")
    private Instant lastHitAt;

    public boolean activeAt(Instant now) {
        return liftedAt == null && (expiresAt == null || expiresAt.isAfter(now));
    }
}
