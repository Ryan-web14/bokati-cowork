package com.sni.bokaticowork.security.center;

import com.sni.bokaticowork.core.audit.security.SecurityAuditService;
import com.sni.bokaticowork.core.audit.security.SecurityEventType;
import com.sni.bokaticowork.core.audit.security.SecurityEvents;
import com.sni.bokaticowork.core.exception.customs.BadRequestException;
import com.sni.bokaticowork.core.exception.customs.ResourceNotFoundException;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import com.sni.bokaticowork.security.admin.support.PrivilegeGuard;
import com.sni.bokaticowork.security.admin.user.model.Users;
import com.sni.bokaticowork.security.admin.user.repository.UserRepository;
import com.sni.bokaticowork.security.admin.user.model.UserPrincipal;
import com.sni.bokaticowork.security.authorization.SecurityRoles;
import com.sni.bokaticowork.security.service.passwordResetService.support.PasswordPolicyValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Centre de securite (05/12/2026) : sessions de tous les comptes, verrouillage, mot de passe defini
 * par un administrateur pour l'equipe, fermeture d'urgence, tableau de bord. Chaque action est un
 * evenement de securite.
 */
@Service
@RequiredArgsConstructor
public class SecurityCenterService {

    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final SecurityAuditService audit;
    private final SecurityEvents events;
    private final PrivilegeGuard privilegeGuard;
    private final PasswordPolicyValidator passwordPolicy;
    private final PasswordEncoder passwordEncoder;

    private PlatformSettings settings;

    @Autowired(required = false)
    void setSettings(PlatformSettings settings) {
        this.settings = settings;
    }

    /** Session ouverte, avec son titulaire. {@code space} : STAFF (back-office) ou CLIENT (portail). */
    public record OpenSession(String sessionId, String space, String userCode, String email, String firstname, String lastname,
                              Instant createdAt, Instant lastAccessAt, Instant expiresAt, String ipAddress, String deviceType,
                              String userAgent) {
    }

    // ------------------------------------------------------------------ tableau de bord

    public Map<String, Object> overview() {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("failedLogins24h", count("SELECT count(*) FROM security_event WHERE event_type = 'LOGIN_FAILURE' AND created_at > now() - interval '24 hours'"));
        view.put("successfulLogins24h", count("SELECT count(*) FROM security_event WHERE event_type = 'LOGIN_SUCCESS' AND created_at > now() - interval '24 hours'"));
        view.put("lockedAccounts", count("SELECT count(*) FROM users WHERE is_account_locked = true AND deleted = false AND (locked_until IS NULL OR locked_until > now())"));
        view.put("activeIpBlocks", count("SELECT count(*) FROM security_ip_block WHERE lifted_at IS NULL AND (expires_at IS NULL OR expires_at > now())"));
        view.put("ipBlocks24h", count("SELECT count(*) FROM security_ip_block WHERE created_at > now() - interval '24 hours'"));
        view.put("openStaffSessions", count("SELECT count(*) FROM user_sessions WHERE revoked = false AND is_active = true AND expired_at > now() AND space = 'STAFF'"));
        view.put("openClientSessions", count("SELECT count(*) FROM user_sessions WHERE revoked = false AND is_active = true AND expired_at > now() AND coalesce(space, 'CLIENT') <> 'STAFF'"));
        view.put("codesRevealed24h", count("SELECT count(*) FROM security_event WHERE event_type = 'CODE_REVEALED' AND created_at > now() - interval '24 hours'"));
        view.put("suspiciousRequests24h", count("SELECT count(*) FROM security_event WHERE event_type = 'SUSPICIOUS_REQUEST' AND created_at > now() - interval '24 hours'"));
        view.put("openSecurityAlerts", count("SELECT count(*) FROM audit_alert WHERE status <> 'RESOLVED' AND rule_code IN ('IP_BLOCKED', 'IP_SUSPECTS', 'CODE_REVEALED', 'FAILED_LOGINS', 'LOCKED_ACCOUNTS')"));
        view.put("staffWithPasswordToChange", count("SELECT count(*) FROM users WHERE must_change_password = true AND deleted = false"));
        return view;
    }

    private long count(String sql) {
        try {
            Long value = jdbc.queryForObject(sql, Long.class);
            return value == null ? 0 : value;
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ sessions

    /** Sessions ouvertes ; {@code space} STAFF, CLIENT ou vide (toutes) ; {@code search} : courriel ou code. */
    public List<OpenSession> openSessions(String space, String search, int page, int size) {
        StringBuilder sql = new StringBuilder("""
                SELECT s.session_id, coalesce(s.space, 'CLIENT') AS space, u.user_id, u.email, u.firstname, u.lastname,
                       s.created_at, s.last_seen, s.expired_at, s.ip_address, s.device_type, s.user_agent
                FROM user_sessions s JOIN users u ON u.id = s.user_id
                WHERE s.revoked = false AND s.is_active = true AND s.expired_at > now()""");
        List<Object> args = new ArrayList<>();
        if ("STAFF".equalsIgnoreCase(space)) {
            sql.append(" AND s.space = 'STAFF'");
        } else if ("CLIENT".equalsIgnoreCase(space)) {
            sql.append(" AND coalesce(s.space, 'CLIENT') <> 'STAFF'");
        }
        if (StringUtils.hasText(search)) {
            sql.append(" AND (lower(u.email) LIKE ? OR u.user_id = ?)");
            args.add("%" + search.trim().toLowerCase() + "%");
            args.add(search.trim());
        }
        sql.append(" ORDER BY s.last_seen DESC LIMIT ? OFFSET ?");
        int limit = Math.max(1, Math.min(200, size));
        args.add(limit);
        args.add(Math.max(0, page) * limit);
        return jdbc.query(sql.toString(), (rs, row) -> new OpenSession(rs.getString("session_id"), rs.getString("space"),
                rs.getString("user_id"), rs.getString("email"), rs.getString("firstname"), rs.getString("lastname"),
                instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("last_seen")), instant(rs.getTimestamp("expired_at")),
                rs.getString("ip_address"), rs.getString("device_type"), rs.getString("user_agent")), args.toArray());
    }

    private static Instant instant(java.sql.Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    /**
     * Fermeture d'urgence de toutes les sessions d'un espace (STAFF, CLIENT ou ALL), sauf celle de
     * l'administrateur qui la demande. Rend le nombre de sessions fermees.
     */
    public int revokeEverySession(String scope, String reason, String currentSessionId) {
        if (!StringUtils.hasText(reason) || reason.trim().length() < 5) {
            throw new BadRequestException("Indiquez le motif de la fermeture des sessions");
        }
        String space = scope == null ? "ALL" : scope.trim().toUpperCase();
        if (!List.of("STAFF", "CLIENT", "ALL").contains(space)) {
            throw new BadRequestException("Portée inconnue : STAFF, CLIENT ou ALL");
        }
        int closed = 0;
        for (OpenSession session : openSessions("ALL".equals(space) ? null : space, null, 0, 200)) {
            if (session.sessionId().equals(currentSessionId)) {
                continue;
            }
            audit.revoke(session.sessionId(), "Fermeture d'urgence : " + reason.trim());
            closed++;
        }
        // Au-dela de 200 sessions, la boucle reprend tant qu'il en reste.
        while (closed > 0 && closed % 200 == 0) {
            List<OpenSession> more = openSessions("ALL".equals(space) ? null : space, null, 0, 200).stream()
                    .filter(session -> !session.sessionId().equals(currentSessionId)).toList();
            if (more.isEmpty()) {
                break;
            }
            for (OpenSession session : more) {
                audit.revoke(session.sessionId(), "Fermeture d'urgence : " + reason.trim());
                closed++;
            }
        }
        events.record(SecurityEventType.SESSION_REVOKED, null, null, null, "scope", space, "sessions", closed, "reason", reason.trim(),
                "emergency", true);
        return closed;
    }

    // ------------------------------------------------------------------ comptes

    private Users user(String userCode) {
        return users.findByUserId(userCode == null ? null : userCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Compte introuvable : " + userCode));
    }

    private static boolean staff(Users user) {
        return SecurityRoles.hasAdminRealmRole(new UserPrincipal(user).getAuthorities());
    }

    /** Verrouille un compte ({@code minutes} vide : jusqu'au deverrouillage) et ferme ses sessions. */
    @Transactional
    public int lock(String userCode, String reason, Integer minutes) {
        if (!StringUtils.hasText(reason)) {
            throw new BadRequestException("Indiquez le motif du verrouillage");
        }
        Users user = user(userCode);
        PrivilegeGuard.Actor actor = privilegeGuard.currentActor();
        privilegeGuard.assertNotSelf(actor, user);
        privilegeGuard.assertMayActOn(actor, user);
        privilegeGuard.assertKeepsASuperAdmin(user);
        user.setIsAccountLocked(true);
        user.setLockedUntil(minutes == null || minutes <= 0 ? null : Instant.now().plus(Duration.ofMinutes(minutes)));
        users.save(user);
        int closed = audit.revokeAll(user.getUserId(), "Compte verrouillé : " + reason.trim());
        events.record(SecurityEventType.ACCOUNT_LOCKED, user.getId(), user.getUserId(), user.getEmail(), "by", actor.email(),
                "reason", reason.trim(), "until", user.getLockedUntil() == null ? "MANUAL_UNLOCK" : user.getLockedUntil().toString());
        return closed;
    }

    @Transactional
    public void unlock(String userCode, String reason) {
        Users user = user(userCode);
        PrivilegeGuard.Actor actor = privilegeGuard.currentActor();
        privilegeGuard.assertMayActOn(actor, user);
        user.setIsAccountLocked(false);
        user.setLockedUntil(null);
        user.setFailedLoginAttempts(0);
        users.save(user);
        events.record(SecurityEventType.ACCOUNT_UNLOCKED, user.getId(), user.getUserId(), user.getEmail(), "by", actor.email(),
                "reason", reason);
    }

    /**
     * Mot de passe defini par un administrateur pour un membre de l'equipe ({@code mustChange}, vrai
     * par defaut : a changer a la connexion suivante). Les sessions du compte sont fermees. Pour un
     * client : un lien de reinitialisation, jamais un mot de passe choisi par l'equipe.
     */
    @Transactional
    public void setStaffPassword(String userCode, String newPassword, Boolean mustChange) {
        Users user = user(userCode);
        if (!staff(user)) {
            throw new BadRequestException("Ce compte n'est pas un compte de l'équipe : envoyez-lui un lien de réinitialisation");
        }
        PrivilegeGuard.Actor actor = privilegeGuard.currentActor();
        privilegeGuard.assertNotSelf(actor, user);
        privilegeGuard.assertMayActOn(actor, user);
        assertStrongStaffPassword(newPassword, user);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(mustChange == null || mustChange);
        user.setIsAccountLocked(false);
        user.setLockedUntil(null);
        user.setFailedLoginAttempts(0);
        users.save(user);
        audit.revokeAll(user.getUserId(), "Mot de passe défini par un administrateur");
        events.record(SecurityEventType.PASSWORD_RESET_BY_ADMIN, user.getId(), user.getUserId(), user.getEmail(), "by", actor.email(),
                "mustChange", user.getMustChangePassword());
    }

    /** Regle commune, plus la longueur de l'equipe (app.security.password.staff-min-length, 10) et sans l'adresse. */
    public void assertStrongStaffPassword(String password, Users user) {
        passwordPolicy.validateOrThrow(password);
        int min = settings == null ? 10 : Math.max(8, settings.integer("app.security.password.staff-min-length", 10));
        if (password.length() < min) {
            throw new BadRequestException("Le mot de passe d'un compte de l'équipe doit contenir au moins " + min + " caractères.");
        }
        String local = user.getEmail() == null ? "" : user.getEmail().split("@")[0].toLowerCase();
        if (local.length() >= 4 && password.toLowerCase().contains(local)) {
            throw new BadRequestException("Le mot de passe ne doit pas reprendre l'adresse du compte.");
        }
    }
}
