package com.sni.bokaticowork.security.threat;

import com.sni.bokaticowork.core.audit.security.SecurityEventType;
import com.sni.bokaticowork.core.audit.security.SecurityEvents;
import com.sni.bokaticowork.core.exception.customs.BadRequestException;
import com.sni.bokaticowork.core.exception.customs.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * Liste noire et liste blanche des adresses IP (lot S4a du plan de securite, 05/12/2026).
 *
 * <p>Les blocages en vigueur et la liste blanche sont gardes en memoire et relus toutes les
 * 30 secondes, et aussitot apres chaque changement : le filtre ne touche jamais la base. Les refus
 * sont comptes en memoire et ecrits a la relecture suivante.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IpBlockService {

    /** Adresse IPv4 ou IPv6, avec ou sans prefixe CIDR : jamais un nom d'hote (pas de resolution DNS). */
    private static final Pattern ADDRESS = Pattern.compile("^(?:[0-9]{1,3}(?:\\.[0-9]{1,3}){3}|[0-9a-fA-F:]{2,39})(?:/[0-9]{1,3})?$");

    private final IpBlockRepository blocks;
    private final IpAllowRepository allows;

    private SecurityEvents securityEvents;

    @Autowired(required = false)
    void setSecurityEvents(SecurityEvents securityEvents) {
        this.securityEvents = securityEvents;
    }

    private record Entry(Long id, IpAddressMatcher matcher, Instant expiresAt) {
    }

    private volatile List<Entry> activeBlocks = List.of();
    private volatile List<IpAddressMatcher> allowed = List.of();
    private final Map<Long, AtomicLong> pendingHits = new ConcurrentHashMap<>();
    private volatile Instant lastHit = null;

    /** Adresse valide (IP ou CIDR) normalisee, ou erreur 400. */
    public static String normalize(String address) {
        String value = address == null ? "" : address.trim().toLowerCase(Locale.ROOT);
        if (!ADDRESS.matcher(value).matches()) {
            throw new BadRequestException("Adresse IP ou plage invalide : " + address + " (exemples : 203.0.113.7, 203.0.113.0/24)");
        }
        int slash = value.indexOf('/');
        if (slash > 0) {
            int prefix = Integer.parseInt(value.substring(slash + 1));
            int max = value.contains(":") ? 128 : 32;
            if (prefix < 8 || prefix > max) {
                throw new BadRequestException("Plage trop large ou invalide : /" + prefix + " (entre /8 et /" + max + ")");
            }
        }
        try {
            new IpAddressMatcher(value);
        } catch (RuntimeException ex) {
            throw new BadRequestException("Adresse IP ou plage invalide : " + address);
        }
        return value;
    }

    private static IpAddressMatcher matcher(String address) {
        try {
            return new IpAddressMatcher(address);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static boolean looksLikeIp(String ip) {
        return ip != null && ADDRESS.matcher(ip.trim()).matches() && !ip.contains("/");
    }

    // ------------------------------------------------------------------ lecture (filtre)

    /** Blocage en vigueur qui couvre cette adresse, compte comme un refus. */
    public Optional<Long> blockingEntry(String ip) {
        if (!looksLikeIp(ip) || isAllowed(ip)) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        for (Entry entry : activeBlocks) {
            if ((entry.expiresAt() == null || entry.expiresAt().isAfter(now)) && matches(entry.matcher(), ip)) {
                pendingHits.computeIfAbsent(entry.id(), id -> new AtomicLong()).incrementAndGet();
                lastHit = now;
                return Optional.of(entry.id());
            }
        }
        return Optional.empty();
    }

    public boolean isBlocked(String ip) {
        if (!looksLikeIp(ip)) {
            return false;
        }
        Instant now = Instant.now();
        return activeBlocks.stream().anyMatch(entry -> (entry.expiresAt() == null || entry.expiresAt().isAfter(now))
                && matches(entry.matcher(), ip));
    }

    public boolean isAllowed(String ip) {
        return looksLikeIp(ip) && allowed.stream().anyMatch(matcher -> matches(matcher, ip));
    }

    private static boolean matches(IpAddressMatcher matcher, String ip) {
        try {
            return matcher != null && matcher.matches(ip.trim());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ------------------------------------------------------------------ relecture

    @Scheduled(fixedDelay = 30_000, initialDelay = 5_000)
    public void refresh() {
        try {
            flushHits();
            Instant now = Instant.now();
            List<Entry> entries = new ArrayList<>();
            for (IpBlock block : blocks.findActive(now)) {
                IpAddressMatcher matcher = matcher(block.getAddress());
                if (matcher != null) {
                    entries.add(new Entry(block.getId(), matcher, block.getExpiresAt()));
                }
            }
            List<IpAddressMatcher> allow = new ArrayList<>();
            for (IpAllow entry : allows.findAll()) {
                IpAddressMatcher matcher = matcher(entry.getAddress());
                if (matcher != null) {
                    allow.add(matcher);
                }
            }
            activeBlocks = List.copyOf(entries);
            allowed = List.copyOf(allow);
        } catch (RuntimeException ex) {
            log.warn("Securite : listes d'adresses IP non relues : {}", ex.getMessage());
        }
    }

    private void flushHits() {
        if (pendingHits.isEmpty()) {
            return;
        }
        Instant at = lastHit == null ? Instant.now() : lastHit;
        for (Long id : List.copyOf(pendingHits.keySet())) {
            AtomicLong counter = pendingHits.remove(id);
            long count = counter == null ? 0 : counter.get();
            if (count > 0) {
                blocks.findById(id).ifPresent(block -> {
                    block.setHitCount((block.getHitCount() == null ? 0 : block.getHitCount()) + count);
                    block.setLastHitAt(at);
                    blocks.save(block);
                });
            }
        }
    }

    // ------------------------------------------------------------------ ecriture

    /** Blocage automatique, a duree croissante selon les recidives des 30 derniers jours. */
    @Transactional
    public IpBlock autoBlock(String ip, int score, String summary, List<Integer> durationsMinutes) {
        String address = normalize(ip);
        long previous = blocks.countByAddressAndSourceAndCreatedAtAfter(address, "AUTO", Instant.now().minus(Duration.ofDays(30)));
        int rank = (int) previous + 1;
        Integer minutes = durationsMinutes.isEmpty() ? 60 : durationsMinutes.get(Math.min(rank, durationsMinutes.size()) - 1);
        IpBlock block = save(address, "AUTO", summary, score, rank, minutes, "SYSTEM");
        record(SecurityEventType.IP_BLOCKED, address, "source", "AUTO", "score", score, "rank", rank,
                "until", block.getExpiresAt() == null ? "PERMANENT" : block.getExpiresAt().toString());
        return block;
    }

    /** Blocage manuel : {@code minutes} vide ou 0 pour un blocage jusqu'a levee. */
    @Transactional
    public IpBlock manualBlock(String address, Integer minutes, String reason, String actor) {
        if (!StringUtils.hasText(reason)) {
            throw new BadRequestException("Indiquez le motif du blocage");
        }
        String normalized = normalize(address);
        IpBlock block = save(normalized, "MANUAL", reason.trim(), null, 1, minutes, actor);
        record(SecurityEventType.IP_BLOCKED, normalized, "source", "MANUAL", "by", actor,
                "until", block.getExpiresAt() == null ? "PERMANENT" : block.getExpiresAt().toString());
        return block;
    }

    private IpBlock save(String address, String source, String reason, Integer score, int rank, Integer minutes, String actor) {
        Instant now = Instant.now();
        IpBlock block = blocks.save(IpBlock.builder()
                .address(address).source(source).reason(cut(reason, 500)).score(score).offenseRank(rank)
                .createdAt(now).createdBy(actor)
                .expiresAt(minutes == null || minutes <= 0 ? null : now.plus(Duration.ofMinutes(minutes)))
                .hitCount(0L).build());
        refreshSoon();
        return block;
    }

    @Transactional
    public IpBlock lift(Long id, String reason, String actor) {
        IpBlock block = blocks.findById(id).orElseThrow(() -> new ResourceNotFoundException("Blocage introuvable"));
        if (block.getLiftedAt() != null) {
            throw new BadRequestException("Ce blocage est déjà levé");
        }
        block.setLiftedAt(Instant.now());
        block.setLiftedBy(actor);
        block.setLiftReason(cut(StringUtils.hasText(reason) ? reason.trim() : null, 500));
        blocks.save(block);
        record(SecurityEventType.IP_UNBLOCKED, block.getAddress(), "by", actor, "reason", block.getLiftReason());
        refreshSoon();
        return block;
    }

    @Transactional
    public IpAllow allow(String address, String label, String actor) {
        String normalized = normalize(address);
        if (allows.findByAddress(normalized).isPresent()) {
            throw new BadRequestException("Cette adresse est déjà dans la liste blanche");
        }
        IpAllow saved = allows.save(IpAllow.builder().address(normalized).label(cut(label, 250)).createdAt(Instant.now())
                .createdBy(actor).build());
        refreshSoon();
        return saved;
    }

    @Transactional
    public void disallow(Long id) {
        IpAllow entry = allows.findById(id).orElseThrow(() -> new ResourceNotFoundException("Entrée de liste blanche introuvable"));
        allows.delete(entry);
        refreshSoon();
    }

    /** Relecture apres la validation de la transaction en cours, ou aussitot hors transaction. */
    private void refreshSoon() {
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            refresh();
                        }
                    });
        } else {
            refresh();
        }
    }

    private void record(SecurityEventType type, String address, Object... details) {
        if (securityEvents == null) {
            return;
        }
        Object[] all = new Object[details.length + 2];
        all[0] = "address";
        all[1] = address;
        System.arraycopy(details, 0, all, 2, details.length);
        securityEvents.record(type, null, null, null, all);
    }

    public List<IpBlock> history(boolean activeOnly, int page, int size) {
        if (activeOnly) {
            return blocks.findActive(Instant.now());
        }
        return blocks.findAllByOrderByCreatedAtDesc(org.springframework.data.domain.PageRequest.of(Math.max(0, page),
                Math.max(1, Math.min(200, size))));
    }

    public List<IpBlock> historyOf(String address) {
        return blocks.findByAddressOrderByCreatedAtDesc(address == null ? "" : address.trim().toLowerCase(Locale.ROOT));
    }

    public List<IpAllow> allowList() {
        return allows.findAllByOrderByCreatedAtDesc();
    }

    private static String cut(String value, int max) {
        return value == null ? null : value.length() > max ? value.substring(0, max) : value;
    }
}
