package com.sni.bokaticowork.security.center;

import com.sni.bokaticowork.core.audit.aop.Audited;
import com.sni.bokaticowork.core.audit.security.SecurityAuditService;
import com.sni.bokaticowork.core.utils.path.ApiPath;
import com.sni.bokaticowork.security.service.tokenService.implementation.JWTService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Centre de securite (05/12/2026), API du module frontend du meme nom. Lecture : droit
 * {@code SECURITY:READ} ; actions : {@code SECURITY:MANAGE} ({@code AdminApiAuthorizationManager},
 * chemin {@code /admin/security}). Jeton du back-office exige, comme toute l'administration.
 */
@RestController
@RequestMapping(ApiPath.V1 + "/admin/security")
@RequiredArgsConstructor
public class SecurityCenterController {

    private final SecurityCenterService center;
    private final SecurityAuditService audit;
    private final JWTService jwtService;

    public record ReasonRequest(String reason) {
    }

    public record LockRequest(String reason, Integer minutes) {
    }

    public record PasswordRequest(String newPassword, Boolean mustChange) {
    }

    public record EmergencyRequest(String scope, String reason) {
    }

    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> overview() {
        return ResponseEntity.ok(center.overview());
    }

    /** {@code space} : STAFF, CLIENT ou vide ; {@code search} : courriel ou code du compte. */
    @GetMapping("/sessions")
    public ResponseEntity<List<SecurityCenterService.OpenSession>> sessions(@RequestParam(required = false) String space,
                                                                           @RequestParam(required = false) String search,
                                                                           @RequestParam(defaultValue = "0") int page,
                                                                           @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(center.openSessions(space, search, page, size));
    }

    @DeleteMapping("/sessions/{sessionId}")
    @Audited(module = "SECURITY", action = "REVOKE_SESSION", ressource = "user_sessions")
    public ResponseEntity<SecurityAuditService.SessionView> revokeSession(@PathVariable String sessionId,
                                                                         @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(audit.revoke(sessionId, reason));
    }

    /** Fermeture d'urgence : toutes les sessions d'un espace, sauf la sienne. */
    @PostMapping("/sessions/revoke-all")
    @Audited(module = "SECURITY", action = "REVOKE_EVERY_SESSION", ressource = "user_sessions")
    public ResponseEntity<Map<String, Object>> revokeEverySession(@RequestBody EmergencyRequest request, HttpServletRequest http) {
        String current = null;
        String header = http.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                current = jwtService.extractSessionId(header.substring(7));
            } catch (RuntimeException ignored) {
                // jeton illisible : aucune session gardee
            }
        }
        int closed = center.revokeEverySession(request == null ? null : request.scope(), request == null ? null : request.reason(), current);
        return ResponseEntity.ok(Map.of("closedSessions", closed));
    }

    @GetMapping("/users/{userCode}/sessions")
    public ResponseEntity<List<SecurityAuditService.SessionView>> userSessions(@PathVariable String userCode,
                                                                               @RequestParam(defaultValue = "true") boolean activeOnly) {
        return ResponseEntity.ok(audit.sessions(userCode, activeOnly));
    }

    @PostMapping("/users/{userCode}/sessions/revoke")
    @Audited(module = "SECURITY", action = "REVOKE_ALL_SESSIONS", ressource = "user_sessions")
    public ResponseEntity<Map<String, Object>> revokeUserSessions(@PathVariable String userCode, @RequestBody(required = false) ReasonRequest request) {
        return ResponseEntity.ok(Map.of("closedSessions", audit.revokeAll(userCode, request == null ? null : request.reason())));
    }

    /** Verrouille le compte et ferme ses sessions ; {@code minutes} vide : jusqu'au deverrouillage. */
    @PostMapping("/users/{userCode}/lock")
    @Audited(module = "SECURITY", action = "LOCK_ACCOUNT", ressource = "user")
    public ResponseEntity<Map<String, Object>> lock(@PathVariable String userCode, @RequestBody LockRequest request) {
        return ResponseEntity.ok(Map.of("closedSessions", center.lock(userCode, request.reason(), request.minutes())));
    }

    @PostMapping("/users/{userCode}/unlock")
    @Audited(module = "SECURITY", action = "UNLOCK_ACCOUNT", ressource = "user")
    public ResponseEntity<Void> unlock(@PathVariable String userCode, @RequestBody(required = false) ReasonRequest request) {
        center.unlock(userCode, request == null ? null : request.reason());
        return ResponseEntity.noContent().build();
    }

    /** Mot de passe defini pour un membre de l'equipe ; a changer a la connexion suivante par defaut. */
    @PostMapping("/users/{userCode}/password")
    @Audited(module = "SECURITY", action = "SET_STAFF_PASSWORD", ressource = "user")
    public ResponseEntity<Void> setStaffPassword(@PathVariable String userCode, @RequestBody PasswordRequest request) {
        center.setStaffPassword(userCode, request.newPassword(), request.mustChange());
        return ResponseEntity.noContent().build();
    }
}
