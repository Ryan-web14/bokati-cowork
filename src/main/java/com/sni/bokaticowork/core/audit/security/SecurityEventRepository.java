package com.sni.bokaticowork.core.audit.security;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SecurityEventRepository extends JpaRepository<SecurityEvent, Long>, JpaSpecificationExecutor<SecurityEvent> {

    /** Lot S4a : evenements recents d'une adresse IP. */
    java.util.List<SecurityEvent> findByIpAddressAndCreatedAtAfterOrderByCreatedAtDesc(String ipAddress, java.time.Instant after,
                                                                                    org.springframework.data.domain.Pageable pageable);
}
