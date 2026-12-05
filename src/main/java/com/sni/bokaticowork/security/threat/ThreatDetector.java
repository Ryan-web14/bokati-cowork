package com.sni.bokaticowork.security.threat;

import com.sni.bokaticowork.core.audit.security.SecurityEventListener;
import com.sni.bokaticowork.core.audit.security.SecurityEventType;
import com.sni.bokaticowork.core.audit.security.SecurityEvents;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Detection d'attaque par adresse IP (lot S4a du plan de securite, 05/12/2026).
 *
 * <p>Chaque evenement de securite rapporte des points a son adresse IP, sur une fenetre glissante
 * ({@code app.security.ip-block.window-minutes}, 15). Au seuil ({@code threshold}, 30), selon le
 * mode ({@code mode}) : {@code BLOCK} bloque l'adresse (duree croissante par recidive,
 * {@code durations-minutes}), {@code OBSERVE} (defaut) trace seulement un blocage propose,
 * {@code OFF} ne compte rien. Une adresse de la liste blanche n'est jamais bloquee.</p>
 *
 * <p>Poids ({@code weights}, cle=points separes par des virgules) : voir {@link #DEFAULT_WEIGHTS}.
 * Au-dela de {@code distinct-accounts} comptes differents vises depuis une meme adresse, chaque
 * compte de plus rapporte {@code DISTINCT_ACCOUNT} points.</p>
 *
 * <p>Etat en memoire (un seul dyno web) : il repart de zero a chaque demarrage, ce qui ne fait que
 * retarder un blocage ; les blocages, eux, sont en base.</p>
 */
@Slf4j
@Component
public class ThreatDetector implements SecurityEventListener {

    static final String PREFIX = "app.security.ip-block.";
    static final String DEFAULT_WEIGHTS = "LOGIN_FAILURE_UNKNOWN=3,LOGIN_FAILURE=2,INVALID_CODE=5,LOGIN_REFUSED_LOCKED=2,"
            + "LOGIN_REFUSED_BACK_OFFICE=3,RATE_LIMITED=5,UNKNOWN_ACCOUNT_REQUEST=3,ACCOUNT_MAIL_THROTTLED=3,"
            + "PUBLIC_REFERENCE_PROBE=2,REFRESH_TOKEN_REUSE=5,ACCESS_DENIED=0,SCAN=15,INJECTION=20,DISTINCT_ACCOUNT=5";
    static final int MAX_TRACKED = 50_000;

    private final IpBlockService blocks;
    private final PlatformSettings settings;
    private SecurityEvents securityEvents;

    public ThreatDetector(IpBlockService blocks, @Autowired(required = false) PlatformSettings settings) {
        this.blocks = blocks;
        this.settings = settings;
    }

    @Autowired(required = false)
    void setSecurityEvents(@Lazy SecurityEvents securityEvents) {
        this.securityEvents = securityEvents;
    }

    /** Points d'une adresse dans la fenetre, avec les comptes vises et le motif de chaque point. */
    private static final class IpState {
        final Deque<Hit> hits = new ArrayDeque<>();
        final Map<String, Instant> logins = new LinkedHashMap<>();
        Instant lastDecisionAt;
    }

    private record Hit(Instant at, int points, String reason) {
    }

    /** Ce que la detection sait d'une adresse. */
    public record Score(String ip, int score, int threshold, List<String> reasons, List<String> logins, boolean blocked, boolean allowed,
                        Instant lastSeenAt) {
    }

    private final Map<String, IpState> states = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------ parametres

    public String mode() {
        String value = settings == null ? "OBSERVE" : settings.text(PREFIX + "mode", "OBSERVE");
        String mode = value == null ? "OBSERVE" : value.trim().toUpperCase(Locale.ROOT);
        return List.of("OFF", "OBSERVE", "BLOCK").contains(mode) ? mode : "OBSERVE";
    }

    public int threshold() {
        return settings == null ? 30 : Math.max(1, settings.integer(PREFIX + "threshold", 30));
    }

    public Duration window() {
        return Duration.ofMinutes(settings == null ? 15 : Math.max(1, settings.integer(PREFIX + "window-minutes", 15)));
    }

    public int distinctAccounts() {
        return settings == null ? 3 : Math.max(1, settings.integer(PREFIX + "distinct-accounts", 3));
    }

    public List<Integer> durations() {
        String value = settings == null ? null : settings.text(PREFIX + "durations-minutes", "60,1440,10080,0");
        List<Integer> durations = new ArrayList<>();
        for (String part : (StringUtils.hasText(value) ? value : "60,1440,10080,0").split("[,; ]+")) {
            try {
                durations.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
                // valeur illisible ignoree
            }
        }
        return durations.isEmpty() ? List.of(60) : durations;
    }

    Map<String, Integer> weights() {
        Map<String, Integer> weights = parse(DEFAULT_WEIGHTS);
        if (settings != null) {
            weights.putAll(parse(settings.text(PREFIX + "weights", "")));
        }
        return weights;
    }

    private static Map<String, Integer> parse(String text) {
        Map<String, Integer> map = new HashMap<>();
        if (!StringUtils.hasText(text)) {
            return map;
        }
        for (String pair : text.split("[,;]")) {
            String[] parts = pair.split("=");
            if (parts.length == 2) {
                try {
                    map.put(parts[0].trim().toUpperCase(Locale.ROOT), Integer.parseInt(parts[1].trim()));
                } catch (NumberFormatException ignored) {
                    // valeur illisible ignoree
                }
            }
        }
        return map;
    }

    // ------------------------------------------------------------------ entree des evenements

    @Override
    public void onSecurityEvent(SecurityEventType type, String ip, String login, Long userId, Map<String, Object> details) {
        if (type == null || !StringUtils.hasText(ip) || "unknown".equals(ip)) {
            return;
        }
        String key = switch (type) {
            case IP_BLOCKED, IP_BLOCK_PROPOSED, IP_UNBLOCKED, LOGIN_SUCCESS, LOGOUT, ACCOUNT_LOCKED, ACCOUNT_UNLOCKED, SESSION_REVOKED,
                 PASSWORD_RESET_COMPLETED, PASSWORD_RESET_BY_ADMIN, SUSPICIOUS_REQUEST -> null;
            case LOGIN_FAILURE -> {
                Object reason = details == null ? null : details.get("reason");
                if (reason != null && String.valueOf(reason).startsWith("INVALID_")) {
                    yield "INVALID_CODE";
                }
                yield userId == null ? "LOGIN_FAILURE_UNKNOWN" : "LOGIN_FAILURE";
            }
            default -> type.name();
        };
        if (key == null) {
            return;
        }
        add(ip, weights().getOrDefault(key, 0), key, login);
    }

    /** Points pour un signal vu par le filtre (balayage, injection). */
    public void signal(String ip, String kind) {
        if (StringUtils.hasText(ip) && !"unknown".equals(ip)) {
            add(ip, weights().getOrDefault(kind, 0), kind, null);
        }
    }

    void add(String ip, int points, String reason, String login) {
        if ("OFF".equals(mode())) {
            return;
        }
        Instant now = Instant.now();
        if (states.size() > MAX_TRACKED) {
            purge();
        }
        IpState state = states.computeIfAbsent(ip, k -> new IpState());
        int score;
        synchronized (state) {
            prune(state, now);
            if (points > 0) {
                state.hits.addLast(new Hit(now, points, reason));
            }
            if (StringUtils.hasText(login)) {
                boolean fresh = !state.logins.containsKey(login.toLowerCase(Locale.ROOT));
                state.logins.put(login.toLowerCase(Locale.ROOT), now);
                if (fresh && state.logins.size() > distinctAccounts()) {
                    state.hits.addLast(new Hit(now, weights().getOrDefault("DISTINCT_ACCOUNT", 5), "DISTINCT_ACCOUNT"));
                }
            }
            score = state.hits.stream().mapToInt(Hit::points).sum();
            if (score < threshold() || (state.lastDecisionAt != null && state.lastDecisionAt.plus(window()).isAfter(now))) {
                return;
            }
            state.lastDecisionAt = now;
        }
        decide(ip, score, state);
    }

    private void decide(String ip, int score, IpState state) {
        if (blocks.isAllowed(ip) || blocks.isBlocked(ip)) {
            return;
        }
        String summary = summary(state, score);
        if ("BLOCK".equals(mode())) {
            try {
                blocks.autoBlock(ip, score, summary, durations());
                log.warn("Securite : adresse {} bloquee automatiquement (score {})", ip, score);
            } catch (RuntimeException ex) {
                log.warn("Securite : blocage de {} impossible : {}", ip, ex.getMessage());
            }
        } else if (securityEvents != null) {
            securityEvents.record(SecurityEventType.IP_BLOCK_PROPOSED, null, null, null, "address", ip, "score", score, "summary", summary);
        }
    }

    private String summary(IpState state, int score) {
        Map<String, Integer> byReason = new LinkedHashMap<>();
        synchronized (state) {
            state.hits.forEach(hit -> byReason.merge(hit.reason(), hit.points(), Integer::sum));
        }
        StringBuilder text = new StringBuilder("Score ").append(score).append(" en ").append(window().toMinutes()).append(" min : ");
        byReason.forEach((reason, points) -> text.append(reason).append(' ').append(points).append(", "));
        synchronized (state) {
            if (!state.logins.isEmpty()) {
                text.append("comptes visés ").append(String.join(" ", state.logins.keySet()));
            }
        }
        return text.toString();
    }

    private void prune(IpState state, Instant now) {
        Instant limit = now.minus(window());
        while (!state.hits.isEmpty() && state.hits.peekFirst().at().isBefore(limit)) {
            state.hits.pollFirst();
        }
        state.logins.values().removeIf(at -> at.isBefore(limit));
    }

    @Scheduled(fixedDelay = 300_000, initialDelay = 300_000)
    public void purge() {
        Instant now = Instant.now();
        states.entrySet().removeIf(entry -> {
            synchronized (entry.getValue()) {
                prune(entry.getValue(), now);
                return entry.getValue().hits.isEmpty() && entry.getValue().logins.isEmpty();
            }
        });
    }

    // ------------------------------------------------------------------ lecture

    public Score score(String ip) {
        IpState state = states.get(ip);
        Instant now = Instant.now();
        if (state == null) {
            return new Score(ip, 0, threshold(), List.of(), List.of(), blocks.isBlocked(ip), blocks.isAllowed(ip), null);
        }
        synchronized (state) {
            prune(state, now);
            List<String> reasons = state.hits.stream().map(hit -> hit.reason() + " +" + hit.points()).toList();
            Instant last = state.hits.isEmpty() ? null : state.hits.peekLast().at();
            return new Score(ip, state.hits.stream().mapToInt(Hit::points).sum(), threshold(), reasons,
                    List.copyOf(state.logins.keySet()), blocks.isBlocked(ip), blocks.isAllowed(ip), last);
        }
    }

    /** Adresses ayant un score, les plus hautes d'abord. */
    public List<Score> suspects(int limit) {
        return states.keySet().stream().map(this::score).filter(score -> score.score() > 0)
                .sorted(Comparator.comparingInt(Score::score).reversed()).limit(Math.max(1, limit)).toList();
    }

    /** Pour les tests. */
    void reset() {
        states.clear();
    }

    static List<String> split(String text) {
        return StringUtils.hasText(text) ? Arrays.stream(text.split("[,;\\s]+")).filter(StringUtils::hasText).toList() : List.of();
    }
}
