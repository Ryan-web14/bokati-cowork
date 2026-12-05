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

/** Adresse IP ou plage de la liste blanche (lot S4a) : jamais bloquee automatiquement. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "security_ip_allow")
public class IpAllow {

    @Id
    @IdGeneration
    @Column(name = "id")
    private Long id;

    @Column(name = "address", nullable = false, length = 64)
    private String address;

    @Column(name = "label", length = 250)
    private String label;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by", length = 250)
    private String createdBy;
}
