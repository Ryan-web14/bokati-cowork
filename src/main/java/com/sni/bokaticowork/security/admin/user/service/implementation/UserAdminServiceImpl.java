package com.sni.bokaticowork.security.admin.user.service.implementation;

import org.springframework.beans.factory.annotation.Autowired;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import com.sni.bokaticowork.core.exception.customs.BadRequestException;
import com.sni.bokaticowork.security.admin.role.model.Role;
import com.sni.bokaticowork.security.admin.role.service.interfaces.RoleService;
import com.sni.bokaticowork.security.admin.support.PrivilegeChangeNotifier;
import com.sni.bokaticowork.security.admin.support.PrivilegeGuard;
import com.sni.bokaticowork.core.exception.customs.ResourceNotFoundException;
import com.sni.bokaticowork.core.communication.mailService.baseService.DefaultEmailSender;
import com.sni.bokaticowork.security.service.passwordResetService.interfaces.PasswordResetService;
import com.sni.bokaticowork.core.generator.password.GeneratorOfPassword;
import com.sni.bokaticowork.core.templateResponse.PaginatedResponse;
import com.sni.bokaticowork.security.admin.role.model.RoleUser;
import com.sni.bokaticowork.security.admin.role.repository.RoleUserRepository;
import com.sni.bokaticowork.security.admin.role.service.interfaces.RoleUserService;
import com.sni.bokaticowork.security.admin.user.dto.request.AdminCreateUserRequest;
import com.sni.bokaticowork.security.admin.user.dto.request.AdminResetUserPasswordRequest;
import com.sni.bokaticowork.security.admin.user.dto.request.AdminUpdateUserRequest;
import com.sni.bokaticowork.security.admin.user.dto.request.UserRequest;
import com.sni.bokaticowork.security.admin.user.dto.response.AdminUserResponse;
import com.sni.bokaticowork.security.admin.user.model.Users;
import com.sni.bokaticowork.security.admin.user.repository.UserRepository;
import com.sni.bokaticowork.security.admin.user.service.interfaces.UserAdminService;
import com.sni.bokaticowork.security.admin.user.service.interfaces.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class UserAdminServiceImpl implements UserAdminService {

    private static final String DEFAULT_STAFF_ROLE = "STAFF";
    private static final int DEFAULT_PASSWORD_LENGTH = 8;

    private final UserService userService;
    private final UserRepository userRepository;
    private final RoleUserService roleUserService;
    private final RoleUserRepository roleUserRepository;
    private final DefaultEmailSender emailSender;
    private final PasswordResetService passwordResetService;
    private final RoleService roleService;
    private final PrivilegeGuard privilegeGuard;
    private final PrivilegeChangeNotifier privilegeChangeNotifier;

    @Value("${app.admin-access-url:https://admin.elleaose.com}")
    private String adminAccessUrl;

    private PlatformSettings platformSettings;

    @Autowired(required = false)
    void setPlatformSettings(PlatformSettings platformSettings) {
        this.platformSettings = platformSettings;
    }

    private static final String ADMIN_ACCESS_URL_KEY = "app.admin-access-url";

    private String adminAccessUrl() {
        return platformSettings == null ? adminAccessUrl : platformSettings.text(ADMIN_ACCESS_URL_KEY, adminAccessUrl);
    }

    @Override
    public AdminUserResponse createUser(AdminCreateUserRequest request, String assignedBy) {
        boolean generatePassword = request.getGeneratePassword() == null || request.getGeneratePassword();
        UserRequest userRequest = UserRequest.builder()
                .email(request.getEmail())
                .firstname(request.getFirstname())
                .lastname(request.getLastname())
                .password(generatePassword ? "GENERATED" : request.getPassword())
                .generatePassword(generatePassword)
                .build();

        List<String> requestedRoles = normalizeRoles(request.getRoleNames());
        if (requestedRoles.isEmpty()) {
            requestedRoles = List.of(DEFAULT_STAFF_ROLE);
        }
        // Creer un compte d'administration, c'est lui attribuer des roles · memes regles qu'une
        // attribution, verifiees avant que le compte n'existe.
        PrivilegeGuard.Actor actor = privilegeGuard.assertMayManageRoles();
        for (String roleName : requestedRoles) {
            privilegeGuard.assertMayGrant(actor, roleByName(roleName));
        }

        Users user = userService.createUser(userRequest);
        for (String roleName : requestedRoles) {
            roleUserService.addRoleToUser(user.getId(), roleName, assignedBy);
        }
        userService.activateUser(user.getEmail());

        String generatedPassword = generatePassword
                ? userService.updateUserPasswordByAdmin(user.getEmail(), null, true)
                : null;

        Users createdUser = userService.getUserByIdForService(user.getId());
        sendAdminUserCreatedEmailAfterCommit(createdUser, requestedRoles);
        privilegeChangeNotifier.notify(actor.email(), "Compte d'administration cree", createdUser.getEmail(),
                "Roles : " + String.join(", ", requestedRoles));
        return toAdminResponse(createdUser, generatedPassword);
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<AdminUserResponse> list(String email, Boolean enabled, Boolean locked, Boolean deleted, String kind, Pageable pageable) {
        Specification<Users> spec = (root, query, cb) -> cb.conjunction();
        // Separation equipe et clients (05/12/2026) : un compte de l'equipe porte un role du back-office.
        if (StringUtils.hasText(kind)) {
            boolean staff = "STAFF".equalsIgnoreCase(kind.trim());
            java.util.Set<String> realm = com.sni.bokaticowork.security.authorization.SecurityRoles.ADMIN_REALM.stream()
                    .map(role -> role.startsWith("ROLE_") ? role.substring(5) : role).collect(java.util.stream.Collectors.toSet());
            spec = spec.and((root, query, cb) -> {
                var sub = query.subquery(Long.class);
                var link = sub.from(com.sni.bokaticowork.security.admin.role.model.RoleUser.class);
                sub.select(cb.literal(1L)).where(cb.equal(link.get("users"), root), link.get("role").get("name").in(realm));
                return staff ? cb.exists(sub) : cb.not(cb.exists(sub));
            });
        }
        if (StringUtils.hasText(email)) {
            spec = spec.and((root, query, cb) -> cb.like(cb.lower(root.get("email")), "%" + email.trim().toLowerCase(Locale.ROOT) + "%"));
        }
        if (enabled != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("isAccountEnabled"), enabled));
        }
        if (locked != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("isAccountLocked"), locked));
        }
        if (deleted != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("deleted"), deleted));
        }
        Page<Users> page = userRepository.findAll(spec, pageable);
        return new PaginatedResponse<>(page.map(user -> toAdminResponse(user, null)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminUserResponse> searchByName(String query) {
        if (!StringUtils.hasText(query)) {
            return userRepository.findAllByDeletedFalse(Pageable.ofSize(20)).stream()
                    .map(user -> toAdminResponse(user, null))
                    .toList();
        }
        return userRepository.searchAdminUsers(query.trim()).stream()
                .map(user -> toAdminResponse(user, null))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserResponse getByCode(String userCode) {
        return toAdminResponse(findByCode(userCode), null);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserResponse getByEmail(String email) {
        return toAdminResponse(userService.getUserByEmailForService(email), null);
    }

    @Override
    public AdminUserResponse update(String userCode, AdminUpdateUserRequest request, String assignedBy) {
        Users user = findByCode(userCode);
        PrivilegeGuard.Actor actor = privilegeGuard.currentActor();
        privilegeGuard.assertMayActOn(actor, user);
        if (Boolean.FALSE.equals(request.getIsAccountEnabled()) || Boolean.TRUE.equals(request.getIsAccountLocked())) {
            privilegeGuard.assertKeepsASuperAdmin(user);
        }
        RoleChange roleChange = request.getRoleNames() == null ? null : planRoleChange(actor, user, request.getRoleNames());
        if (StringUtils.hasText(request.getEmail())
                && !user.getEmail().equalsIgnoreCase(request.getEmail())
                && userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new BadRequestException("Un utilisateur existe deja avec cet email");
        }
        if (StringUtils.hasText(request.getEmail())) {
            user.setEmail(request.getEmail().trim().toLowerCase(Locale.ROOT));
        }
        if (StringUtils.hasText(request.getFirstname())) {
            user.setFirstname(request.getFirstname().trim());
        }
        if (StringUtils.hasText(request.getLastname())) {
            user.setLastname(request.getLastname().trim());
        }
        if (request.getIsAccountEnabled() != null) {
            user.setIsAccountEnabled(request.getIsAccountEnabled());
        }
        if (request.getIsAccountLocked() != null) {
            user.setIsAccountLocked(request.getIsAccountLocked());
        }
        userRepository.save(user);

        if (request.getRoleNames() != null) {
            syncRoles(user, request.getRoleNames(), assignedBy);
        }
        if (roleChange != null && !roleChange.isEmpty()) {
            privilegeChangeNotifier.notify(actor.email(), "Roles d'un compte modifies", user.getEmail(),
                    roleChange.describe());
        }
        return toAdminResponse(userService.getUserByIdForService(user.getId()), null);
    }

    @Override
    public AdminUserResponse activate(String userCode) {
        Users user = findByCode(userCode);
        privilegeGuard.assertMayActOn(privilegeGuard.currentActor(), user);
        userService.activateUser(user.getEmail());
        return toAdminResponse(userService.getUserByIdForService(user.getId()), null);
    }

    @Override
    public AdminUserResponse deactivate(String userCode) {
        Users user = findByCode(userCode);
        privilegeGuard.assertMayActOn(privilegeGuard.currentActor(), user);
        privilegeGuard.assertKeepsASuperAdmin(user);
        userService.deactivateUser(user.getEmail());
        return toAdminResponse(userService.getUserByIdForService(user.getId()), null);
    }

    private com.sni.bokaticowork.core.audit.security.SecurityEvents securityEvents;

    /** Lot A2 : evenements de securite (facultatif dans les tests). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setSecurityEvents(com.sni.bokaticowork.core.audit.security.SecurityEvents securityEvents) {
        this.securityEvents = securityEvents;
    }

    @Override
    public AdminUserResponse unlock(String userCode) {
        Users user = findByCode(userCode);
        privilegeGuard.assertMayActOn(privilegeGuard.currentActor(), user);
        user.setIsAccountLocked(false);
        user.setLockedUntil(null);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);
        if (securityEvents != null) {
            securityEvents.record(com.sni.bokaticowork.core.audit.security.SecurityEventType.ACCOUNT_UNLOCKED, user.getId(), user.getUserId(), user.getEmail(),
                    "by", privilegeGuard.currentActor() == null ? null : privilegeGuard.currentActor().email());
        }
        return toAdminResponse(userService.getUserByIdForService(user.getId()), null);
    }

    @Override
    public AdminUserResponse resetPassword(String userCode, AdminResetUserPasswordRequest request) {
        Users user = findByCode(userCode);
        // Le mot de passe genere est rendu a l'appelant · sans ce controle, reinitialiser celui
        // d'un super-administrateur suffisait a se connecter a sa place.
        privilegeGuard.assertMayActOn(privilegeGuard.currentActor(), user);
        boolean generate = request == null || request.getGeneratePassword() == null || request.getGeneratePassword();
        String generatedPassword = null;
        if (generate) {
            generatedPassword = GeneratorOfPassword.generatePassword(DEFAULT_PASSWORD_LENGTH);
            userService.resetUserPassword(user, generatedPassword);
        } else {
            if (request == null || !StringUtils.hasText(request.getNewPassword())) {
                throw new BadRequestException("Le nouveau mot de passe est requis si la generation automatique est desactivee");
            }
            userService.resetUserPassword(user, request.getNewPassword());
        }
        user.setFailedLoginAttempts(0);
        user.setIsAccountLocked(false);
        user.setLockedUntil(null);
        userRepository.save(user);
        if (securityEvents != null) {
            securityEvents.record(com.sni.bokaticowork.core.audit.security.SecurityEventType.PASSWORD_RESET_BY_ADMIN, user.getId(), user.getUserId(), user.getEmail(),
                    "generated", generate);
        }
        return toAdminResponse(userService.getUserByIdForService(user.getId()), generatedPassword);
    }

    @Override
    public void initiatePasswordReset(String userId, String actor) {
        Users user = userRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable : " + userId));
        privilegeGuard.assertMayActOn(privilegeGuard.currentActor(), user);
        passwordResetService.generatePasswordResetToken(user, actor);
        log.info("Admin password reset initiated for {} by {}", userId, actor);
    }

    @Override
    public void archive(String userCode) {
        Users user = findByCode(userCode);
        privilegeGuard.assertMayActOn(privilegeGuard.currentActor(), user);
        privilegeGuard.assertKeepsASuperAdmin(user);
        userService.softDeleteUser(user.getEmail());
    }

    private Users findByCode(String userCode) {
        return userRepository.findByUserId(userCode)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable : " + userCode));
    }

    private Role roleByName(String roleName) {
        return roleService.getRoleByNameService(roleName)
                .orElseThrow(() -> new ResourceNotFoundException("Role introuvable : " + roleName));
    }

    /** Ce qu'une liste de roles ajoute et retire au compte. */
    private record RoleChange(List<String> added, List<String> removed) {
        boolean isEmpty() {
            return added.isEmpty() && removed.isEmpty();
        }

        String describe() {
            return "Ajoutes : " + (added.isEmpty() ? "aucun" : String.join(", ", added))
                    + " · retires : " + (removed.isEmpty() ? "aucun" : String.join(", ", removed));
        }
    }

    /**
     * Verifie le changement de roles avant de l'appliquer.
     *
     * <p>Une liste identique a l'existant ne change rien et ne demande rien · le formulaire
     * d'edition renvoie les roles a chaque enregistrement, meme quand on ne touche qu'au nom.</p>
     */
    private RoleChange planRoleChange(PrivilegeGuard.Actor actor, Users user, List<String> roleNames) {
        List<String> wanted = normalizeRoles(roleNames);
        List<String> current = roleUserRepository.findByUserId(user.getId()).stream()
                .map(assignment -> assignment.getRole().getName())
                .toList();
        List<String> added = wanted.stream().filter(name -> !current.contains(name)).toList();
        List<String> removed = current.stream().filter(name -> !wanted.contains(name)).toList();
        RoleChange change = new RoleChange(added, removed);
        if (change.isEmpty()) {
            return change;
        }
        privilegeGuard.assertMayManageRoles();
        privilegeGuard.assertNotSelf(actor, user);
        for (String name : added) {
            privilegeGuard.assertMayGrant(actor, roleByName(name));
        }
        for (String name : removed) {
            privilegeGuard.assertMayGrant(actor, roleByName(name));
            if (PrivilegeGuard.SUPER_ADMIN.equalsIgnoreCase(name)) {
                privilegeGuard.assertKeepsASuperAdmin(user);
            }
        }
        return change;
    }

    private void syncRoles(Users user, List<String> roleNames, String assignedBy) {
        List<String> normalized = normalizeRoles(roleNames);
        List<RoleUser> currentAssignments = roleUserRepository.findByUserId(user.getId());
        for (RoleUser assignment : currentAssignments) {
            if (!normalized.contains(assignment.getRole().getName())) {
                roleUserService.deleteRoleFromUser(user.getId(), assignment.getRole().getId());
            }
        }
        for (String roleName : normalized) {
            roleUserService.addRoleToUser(user.getId(), roleName, assignedBy);
        }
    }

    private List<String> normalizeRoles(List<String> roles) {
        if (roles == null) {
            return List.of();
        }
        return roles.stream()
                .filter(StringUtils::hasText)
                .map(item -> item.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
    }

    private AdminUserResponse toAdminResponse(Users user, String generatedPassword) {
        List<String> roleNames = roleUserRepository.findByUserId(user.getId()).stream()
                .map(roleUser -> roleUser.getRole().getName())
                .distinct()
                .sorted()
                .toList();
        return AdminUserResponse.builder()
                .id(user.getId())
                .userId(user.getUserId())
                .email(user.getEmail())
                .firstname(user.getFirstname())
                .lastname(user.getLastname())
                .accountEnabled(user.getIsAccountEnabled())
                .accountLocked(user.getIsAccountLocked())
                .accountExpired(user.getIsAccountExpired())
                .deleted(user.isDeleted())
                .failedLoginAttempts(user.getFailedLoginAttempts())
                .lastLogin(user.getLastLogin())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .roleNames(roleNames)
                .generatedPassword(generatedPassword)
                .build();
    }

    private void sendAdminUserCreatedEmailAfterCommit(Users user, List<String> roleNames) {
        if (user == null || !StringUtils.hasText(user.getEmail())) {
            return;
        }
        Runnable task = () -> {
            try {
                String html = buildAdminWelcomeEmail(user, roleNames);
                emailSender.sendHtmlEmail(user.getEmail(), "Votre acces administrateur Bokati", html);
            } catch (MessagingException ex) {
                log.warn("Unable to send admin user creation email to {}", user.getEmail(), ex);
            }
        };
        runAfterCommit(task);
    }

    private String buildAdminWelcomeEmail(Users user, List<String> roleNames) {
        String roles = roleNames == null || roleNames.isEmpty()
                ? "Aucun role specifique"
                : String.join(", ", roleNames);
        String adminAccessUrl = adminAccessUrl();
        String accessUrl = StringUtils.hasText(adminAccessUrl) ? adminAccessUrl.trim() : "https://admin.elleaose.com";
        return """
                <!doctype html>
                <html>
                <body style="font-family:Arial,sans-serif;color:#1f2937;line-height:1.5;margin:0;padding:24px;background:#f8fafc;">
                  <div style="max-width:640px;margin:0 auto;background:#ffffff;border:1px solid #e5e7eb;border-radius:8px;padding:24px;">
                    <h2 style="margin:0 0 16px;color:#111827;">Votre acces administrateur est pret</h2>
                    <p>Bonjour,</p>
                    <p>Un compte administrateur Bokati a ete cree pour vous. Vous pouvez acceder a l'espace d'administration avec les informations ci-dessous.</p>
                    <table style="width:100%%;border-collapse:collapse;margin:18px 0;">
                      <tr><td style="padding:8px;border-bottom:1px solid #e5e7eb;color:#6b7280;">Adresse email</td><td style="padding:8px;border-bottom:1px solid #e5e7eb;"><strong>%s</strong></td></tr>
                      <tr><td style="padding:8px;border-bottom:1px solid #e5e7eb;color:#6b7280;">Roles</td><td style="padding:8px;border-bottom:1px solid #e5e7eb;">%s</td></tr>
                      <tr><td style="padding:8px;border-bottom:1px solid #e5e7eb;color:#6b7280;">Adresse d'acces</td><td style="padding:8px;border-bottom:1px solid #e5e7eb;"><a href="%s">%s</a></td></tr>
                    </table>
                    <p>Pour des raisons de securite, le mot de passe n'est pas inclus dans cet email. Utilisez le mot de passe communique par votre administrateur ou la procedure de reinitialisation si necessaire.</p>
                    <p style="margin-top:24px;color:#6b7280;font-size:13px;">Si vous n'etes pas a l'origine de cette demande, veuillez contacter l'administration.</p>
                  </div>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(user.getEmail()),
                HtmlUtils.htmlEscape(roles),
                HtmlUtils.htmlEscape(accessUrl),
                HtmlUtils.htmlEscape(accessUrl)
        );
    }

    private void runAfterCommit(Runnable task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
            return;
        }
        task.run();
    }
}
