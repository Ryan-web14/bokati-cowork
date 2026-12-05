package com.sni.bokaticowork.security.threat;

import com.sni.bokaticowork.core.audit.security.SecurityEventType;
import com.sni.bokaticowork.core.audit.security.SecurityEvents;
import com.sni.bokaticowork.core.exception.customs.BadRequestException;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lot S4a : score d'attaque par adresse IP, blocage automatique, mode observation, filtre. */
class ThreatDetectorTest {

    private static final String ATTACKER = "64.111.92.4";

    private final IpBlockService blocks = mock(IpBlockService.class);
    private final SecurityEvents events = mock(SecurityEvents.class);
    private final Map<String, String> values = new HashMap<>();

    private ThreatDetector detector() {
        PlatformSettings settings = mock(PlatformSettings.class, invocation -> {
            String key = invocation.getArgument(0);
            Object fallback = invocation.getArguments().length > 1 ? invocation.getArgument(1) : null;
            if (!values.containsKey(key)) {
                return fallback;
            }
            return switch (invocation.getMethod().getName()) {
                case "integer" -> Integer.parseInt(values.get(key));
                case "bool" -> Boolean.parseBoolean(values.get(key));
                default -> values.get(key);
            };
        });
        ThreatDetector detector = new ThreatDetector(blocks, settings);
        detector.setSecurityEvents(events);
        return detector;
    }

    /** L'attaque observee le 05/12 : comptes inexistants, super-administrateur, reinitialisations, /verify. */
    private void replayAttack(ThreatDetector detector) {
        detector.onSecurityEvent(SecurityEventType.LOGIN_FAILURE, ATTACKER, "probe-nonexistent3@elleaose.com", null, Map.of());
        detector.onSecurityEvent(SecurityEventType.LOGIN_FAILURE, ATTACKER, "probe-nonexistent3@elleaose.com", null, Map.of());
        detector.onSecurityEvent(SecurityEventType.LOGIN_FAILURE, ATTACKER, "contact@elleaose.com", 9L, Map.of());
        detector.onSecurityEvent(SecurityEventType.LOGIN_FAILURE, ATTACKER, "admin@snc-cg.com", null, Map.of());
        detector.onSecurityEvent(SecurityEventType.UNKNOWN_ACCOUNT_REQUEST, ATTACKER, "probe@elleaose.com", null, Map.of());
        detector.onSecurityEvent(SecurityEventType.RATE_LIMITED, ATTACKER, null, null, Map.of());
        detector.onSecurityEvent(SecurityEventType.PUBLIC_REFERENCE_PROBE, ATTACKER, null, null, Map.of());
        detector.onSecurityEvent(SecurityEventType.RATE_LIMITED, ATTACKER, null, null, Map.of());
        detector.onSecurityEvent(SecurityEventType.ACCOUNT_MAIL_THROTTLED, ATTACKER, "admin@kerservice.com", 4L, Map.of());
    }

    @Test
    @DisplayName("Mode BLOCK : l'attaque du 05/12 bloque l'adresse, une seule fois")
    void theObservedAttackGetsBlocked() {
        values.put("app.security.ip-block.mode", "BLOCK");
        ThreatDetector detector = detector();

        replayAttack(detector);
        replayAttack(detector);

        verify(blocks).autoBlock(eq(ATTACKER), anyInt(), anyString(), eq(List.of(60, 1440, 10080, 0)));
        assertThat(detector.score(ATTACKER).score()).isGreaterThanOrEqualTo(30);
        assertThat(detector.score(ATTACKER).logins()).contains("admin@snc-cg.com", "admin@kerservice.com");
    }

    @Test
    @DisplayName("Mode OBSERVE : rien n'est bloque, un blocage propose est trace (BLOCK par defaut depuis le 05/12)")
    void observeModeOnlyProposes() {
        values.put("app.security.ip-block.mode", "OBSERVE");
        ThreatDetector detector = detector();

        replayAttack(detector);

        verify(blocks, never()).autoBlock(anyString(), anyInt(), anyString(), anyList());
        verify(events).record(eq(SecurityEventType.IP_BLOCK_PROPOSED), any(), any(), any(), any(Object[].class));
        assertThat(detector.suspects(10)).extracting(ThreatDetector.Score::ip).containsExactly(ATTACKER);
    }

    @Test
    @DisplayName("Liste blanche : jamais bloquee ; un utilisateur qui se trompe deux fois reste loin du seuil")
    void allowListedAndOrdinaryUsersAreNotBlocked() {
        values.put("app.security.ip-block.mode", "BLOCK");
        when(blocks.isAllowed("10.0.0.1")).thenReturn(true);
        ThreatDetector detector = detector();
        for (int i = 0; i < 20; i++) {
            detector.onSecurityEvent(SecurityEventType.RATE_LIMITED, "10.0.0.1", null, null, Map.of());
        }
        detector.onSecurityEvent(SecurityEventType.LOGIN_FAILURE, "102.129.75.68", "caissier@elleaose.com", 3L, Map.of());
        detector.onSecurityEvent(SecurityEventType.LOGIN_FAILURE, "102.129.75.68", "caissier@elleaose.com", 3L, Map.of());

        verify(blocks, never()).autoBlock(anyString(), anyInt(), anyString(), anyList());
        assertThat(detector.score("102.129.75.68").score()).isEqualTo(4);
    }

    @Test
    @DisplayName("Poids remplaces par le parametre, et mode OFF : rien n'est compte")
    void weightsAndOffAreSettings() {
        values.put("app.security.ip-block.weights", "LOGIN_FAILURE=10");
        ThreatDetector detector = detector();
        detector.onSecurityEvent(SecurityEventType.LOGIN_FAILURE, "1.2.3.4", "a@b.cg", 1L, Map.of());
        assertThat(detector.score("1.2.3.4").score()).isEqualTo(10);

        values.put("app.security.ip-block.mode", "OFF");
        detector.onSecurityEvent(SecurityEventType.LOGIN_FAILURE, "5.6.7.8", "a@b.cg", 1L, Map.of());
        assertThat(detector.score("5.6.7.8").score()).isZero();
    }

    @Test
    @DisplayName("Filtre : une adresse bloquee recoit 403 « Accès refusé » ; un balayage /.env ajoute des points")
    void theFilterRefusesBlockedAddressesAndSpotsScans() throws Exception {
        ThreatDetector detector = mock(ThreatDetector.class);
        when(detector.mode()).thenReturn("BLOCK");
        com.sni.bokaticowork.security.ratelimit.ClientIpResolver resolver = mock(com.sni.bokaticowork.security.ratelimit.ClientIpResolver.class);
        when(resolver.resolve(any())).thenReturn(ATTACKER);
        when(blocks.blockingEntry(ATTACKER)).thenReturn(java.util.Optional.of(1L), java.util.Optional.empty());
        IpBlockFilter filter = new IpBlockFilter(blocks, detector, resolver);

        MockHttpServletResponse refused = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("POST", "/sni/api/v1/auth/login"), refused, new MockFilterChain());
        assertThat(refused.getStatus()).isEqualTo(403);
        assertThat(refused.getContentAsString()).contains("ACCESS_BLOCKED", "Accès refusé");

        MockHttpServletResponse scanned = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/.env"), scanned, new MockFilterChain());
        assertThat(scanned.getStatus()).isEqualTo(200);
        verify(detector).signal(ATTACKER, "SCAN");
    }

    @Test
    @DisplayName("Adresses : IP et plages acceptees, nom d'hote et plage trop large refuses")
    void addressesAreValidated() {
        assertThat(IpBlockService.normalize(" 64.111.92.4 ")).isEqualTo("64.111.92.4");
        assertThat(IpBlockService.normalize("203.0.113.0/24")).isEqualTo("203.0.113.0/24");
        assertThat(IpBlockService.normalize("2001:DB8::1")).isEqualTo("2001:db8::1");
        assertThatThrownBy(() -> IpBlockService.normalize("exemple.com")).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> IpBlockService.normalize("10.0.0.0/4")).isInstanceOf(BadRequestException.class);
    }
}
