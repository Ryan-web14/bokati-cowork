package com.sni.bokaticowork.security.threat;

import com.sni.bokaticowork.core.audit.security.SecurityEventType;
import com.sni.bokaticowork.core.audit.security.SecurityEvents;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import com.sni.bokaticowork.security.ratelimit.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Premier filtre de chaque requete (lot S4a) : une adresse IP bloquee recoit 403 « Accès refusé »
 * sur toute l'application, avant l'authentification et la limitation de debit. Il repere aussi
 * les requetes de balayage (chemins connus des robots) et d'injection, qui nourrissent le score
 * de l'adresse sans bloquer la requete elle-meme.
 */
@Component
@RequiredArgsConstructor
public class IpBlockFilter extends OncePerRequestFilter {

    static final String SCAN_PATHS_KEY = "app.security.ip-block.scan-paths";
    static final String DEFAULT_SCAN_PATHS = "/.env,/.git,/wp-admin,/wp-login.php,/xmlrpc.php,/phpmyadmin,/actuator/env,"
            + "/actuator/heapdump,/server-status,/.aws,/config.json,/vendor/phpunit,/cgi-bin,/boaform,/.DS_Store";

    /** Motifs d'injection courants dans le chemin ou les parametres (decodes, en minuscules). */
    private static final List<Pattern> INJECTION = List.of(
            Pattern.compile("union\\s+(all\\s+)?select"),
            Pattern.compile("'\\s*or\\s*'?\\d+'?\\s*=\\s*'?\\d+"),
            Pattern.compile("<\\s*script"),
            Pattern.compile("javascript:"),
            Pattern.compile("\\.\\./\\.\\./"),
            Pattern.compile("information_schema"),
            Pattern.compile("\\bsleep\\s*\\(\\s*\\d+"),
            Pattern.compile("%00|\\x00"),
            Pattern.compile("\\$\\{jndi:"));

    private final IpBlockService blocks;
    private final ThreatDetector detector;
    private final ClientIpResolver clientIpResolver;

    private PlatformSettings settings;
    private SecurityEvents securityEvents;

    @Autowired(required = false)
    void setSettings(PlatformSettings settings) {
        this.settings = settings;
    }

    @Autowired(required = false)
    void setSecurityEvents(SecurityEvents securityEvents) {
        this.securityEvents = securityEvents;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String ip = clientIpResolver.resolve(request);
        if (!"OFF".equals(detector.mode()) && blocks.blockingEntry(ip).isPresent()) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"errorCode\":\"ACCESS_BLOCKED\",\"status\":403,\"message\":\"Accès refusé\"}");
            return;
        }
        inspect(request, ip);
        chain.doFilter(request, response);
    }

    private void inspect(HttpServletRequest request, String ip) {
        try {
            String path = request.getRequestURI() == null ? "" : request.getRequestURI().toLowerCase(Locale.ROOT);
            String query = request.getQueryString() == null ? "" : request.getQueryString();
            String decoded = URLDecoder.decode(path + "?" + query, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (scanPaths().stream().anyMatch(path::startsWith)) {
                suspicious(request, ip, "SCAN");
            } else if (INJECTION.stream().anyMatch(pattern -> pattern.matcher(decoded).find())) {
                suspicious(request, ip, "INJECTION");
            }
        } catch (RuntimeException ignored) {
            // une requete illisible n'est pas un motif de refus ici
        }
    }

    private void suspicious(HttpServletRequest request, String ip, String kind) {
        detector.signal(ip, kind);
        if (securityEvents != null) {
            securityEvents.recordThrottled("suspicious|" + ip + "|" + kind, SecurityEventType.SUSPICIOUS_REQUEST, null, null, null, request,
                    "kind", kind);
        }
    }

    private List<String> scanPaths() {
        String value = settings == null ? DEFAULT_SCAN_PATHS : settings.text(SCAN_PATHS_KEY, DEFAULT_SCAN_PATHS);
        return ThreatDetector.split(StringUtils.hasText(value) ? value : DEFAULT_SCAN_PATHS).stream()
                .map(item -> item.toLowerCase(Locale.ROOT)).toList();
    }
}
