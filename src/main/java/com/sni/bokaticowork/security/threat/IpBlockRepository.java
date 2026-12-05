package com.sni.bokaticowork.security.threat;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

public interface IpBlockRepository extends JpaRepository<IpBlock, Long> {

    /** Blocages en vigueur : non leves et non echus. */
    @Query("SELECT b FROM IpBlock b WHERE b.liftedAt IS NULL AND (b.expiresAt IS NULL OR b.expiresAt > :now) ORDER BY b.createdAt DESC")
    List<IpBlock> findActive(Instant now);

    List<IpBlock> findByAddressOrderByCreatedAtDesc(String address);

    List<IpBlock> findAllByOrderByCreatedAtDesc(org.springframework.data.domain.Pageable pageable);

    /** Blocages automatiques d'une adresse depuis une date : rang de la recidive. */
    long countByAddressAndSourceAndCreatedAtAfter(String address, String source, Instant since);
}
