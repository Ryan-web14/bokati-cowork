package com.sni.bokaticowork.security.center;

import com.sni.bokaticowork.core.audit.security.SecurityAuditService;
import com.sni.bokaticowork.core.audit.security.SecurityEvents;
import com.sni.bokaticowork.core.exception.customs.BadRequestException;
import com.sni.bokaticowork.security.admin.role.model.Role;
import com.sni.bokaticowork.security.admin.role.model.RoleUser;
import com.sni.bokaticowork.security.admin.support.PrivilegeGuard;
import com.sni.bokaticowork.security.admin.user.model.Users;
import com.sni.bokaticowork.security.admin.user.repository.UserRepository;
import com.sni.bokaticowork.security.service.passwordResetService.support.PasswordPolicyValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Centre de securite : mot de passe defini pour l'equipe, jamais pour un client ; changement exige. */
class SecurityCenterServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final SecurityAuditService audit = mock(SecurityAuditService.class);
    private final PrivilegeGuard guard = mock(PrivilegeGuard.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final SecurityCenterService center = new SecurityCenterService(mock(JdbcTemplate.class), users, audit, mock(SecurityEvents.class),
            guard, new PasswordPolicyValidator(), encoder);

    private Users account(String code, String role) {
        Users user = Users.builder().id(5L).userId(code).email("sara.pembet@elleaose.com").isAccountEnabled(true).build();
        Role granted = new Role();
        granted.setName(role);
        granted.setIsActive(true);
        RoleUser link = new RoleUser();
        link.setRole(granted);
        link.setUsers(user);
        user.setRoleUsers(Set.of(link));
        when(users.findByUserId(code)).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    @DisplayName("Membre de l'equipe : mot de passe pose, changement exige, sessions fermees")
    void anAdministratorSetsAStaffPassword() {
        Users staff = account("USR-1", "CASHIER");
        when(guard.currentActor()).thenReturn(new PrivilegeGuard.Actor(1L, "admin@sni-cg.com", Set.of("ROLE_ADMIN")));
        when(encoder.encode(anyString())).thenReturn("empreinte");

        center.setStaffPassword("USR-1", "Caisse-Nouvelle-2026", null);

        assertThat(staff.getPasswordHash()).isEqualTo("empreinte");
        assertThat(staff.getMustChangePassword()).isTrue();
        verify(audit).revokeAll("USR-1", "Mot de passe défini par un administrateur");
    }

    @Test
    @DisplayName("Client : refus, un lien de reinitialisation s'impose ; mot de passe de l'equipe trop court ou reprenant l'adresse : refus")
    void clientsAndWeakStaffPasswordsAreRefused() {
        account("USR-2", "MEMBER");
        assertThatThrownBy(() -> center.setStaffPassword("USR-2", "Client-Mot-2026", true))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("lien de réinitialisation");

        Users staff = account("USR-3", "ADMIN");
        assertThatThrownBy(() -> center.assertStrongStaffPassword("Court-12", staff)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> center.assertStrongStaffPassword("sara.pembet-2026x", staff)).isInstanceOf(BadRequestException.class);
    }
}
