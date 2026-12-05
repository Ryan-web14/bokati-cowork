package com.sni.bokaticowork.security.center;

import com.sni.bokaticowork.core.audit.aop.Audited;
import com.sni.bokaticowork.core.audit.security.SecurityAuditService;
import com.sni.bokaticowork.core.audit.security.SecurityEventType;
import com.sni.bokaticowork.core.audit.security.SecurityEvents;
import com.sni.bokaticowork.core.exception.customs.BadRequestException;
import com.sni.bokaticowork.core.utils.path.ApiPath;
import com.sni.bokaticowork.security.admin.user.model.UserPrincipal;
import com.sni.bokaticowork.security.admin.user.model.Users;
import com.sni.bokaticowork.security.admin.user.repository.UserRepository;
import com.sni.bokaticowork.security.authorization.SecurityRoles;
import com.sni.bokaticowork.security.service.passwordResetService.support.PasswordPolicyValidator;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Changement de son propre mot de passe (05/12/2026), seule route ouverte quand un administrateur a
 * defini le mot de passe ({@code passwordChangeRequired}). Les autres sessions du compte sont
 * fermees ; celle en cours reste ouverte.
 */
@RestController
@RequestMapping(ApiPath.V1 + "/auth/password")
@RequiredArgsConstructor
public class PasswordChangeController {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyValidator passwordPolicy;
    private final SecurityCenterService center;
    private final SecurityAuditService audit;
    private final SecurityEvents events;

    public record ChangeRequest(String currentPassword, String newPassword) {
    }

    @PostMapping("/change")
    @Audited(module = "SECURITY", action = "CHANGE_OWN_PASSWORD", ressource = "user")
    @Transactional
    public ResponseEntity<Map<String, Object>> change(@RequestBody ChangeRequest request, Authentication authentication,
                                                      HttpServletRequest http) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            throw new BadRequestException("Connexion requise");
        }
        Users user = users.findById(principal.getUser().getId()).orElseThrow(() -> new BadRequestException("Compte introuvable"));
        if (request == null || request.currentPassword() == null || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Le mot de passe actuel est incorrect");
        }
        if (request.newPassword() == null || passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Choisissez un mot de passe différent de l'actuel");
        }
        if (SecurityRoles.hasAdminRealmRole(new UserPrincipal(user).getAuthorities())) {
            center.assertStrongStaffPassword(request.newPassword(), user);
        } else {
            passwordPolicy.validateOrThrow(request.newPassword());
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        users.save(user);
        Object current = http.getAttribute("sessionId");
        int closed = 0;
        for (SecurityAuditService.SessionView session : audit.sessions(user.getUserId(), true)) {
            if (!session.sessionId().equals(current)) {
                audit.revoke(session.sessionId(), "Mot de passe changé par le titulaire");
                closed++;
            }
        }
        events.record(SecurityEventType.PASSWORD_RESET_COMPLETED, user.getId(), user.getUserId(), user.getEmail(), "by", "SELF",
                "otherSessionsClosed", closed);
        return ResponseEntity.ok(Map.of("otherSessionsClosed", closed));
    }
}
