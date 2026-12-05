package com.sni.bokaticowork.security.threat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IpAllowRepository extends JpaRepository<IpAllow, Long> {

    List<IpAllow> findAllByOrderByCreatedAtDesc();

    Optional<IpAllow> findByAddress(String address);
}
