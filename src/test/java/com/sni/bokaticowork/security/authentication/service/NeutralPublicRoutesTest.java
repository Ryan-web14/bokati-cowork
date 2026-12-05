package com.sni.bokaticowork.security.authentication.service;

import com.sni.bokaticowork.core.exception.customs.ResourceNotFoundException;
import com.sni.bokaticowork.security.admin.user.model.Users;
import com.sni.bokaticowork.security.admin.user.service.interfaces.UserService;
import com.sni.bokaticowork.security.authentication.dto.response.OttResponse;
import com.sni.bokaticowork.security.authentication.service.implementation.AuthenticationServiceImpl;
import com.sni.bokaticowork.security.authentication.service.interfaces.OneTimeTokenService;
import com.sni.bokaticowork.security.authentication.service.support.AccountMailGuard;
import com.sni.bokaticowork.security.service.passwordResetService.interfaces.PasswordResetService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lot S0-bis du plan de securite (05/12/2026) : rien ne revele un compte, pas de harcelement par courriel. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NeutralPublicRoutesTest {

    @Mock private UserService userService;
    @Mock private OneTimeTokenService oneTimeTokenService;
    @Mock private PasswordResetService passwordResetService;
    @Mock private AccountMailGuard mailGuard;
    @InjectMocks private AuthenticationServiceImpl service;

    private Users known() {
        Users user = Users.builder().id(1L).email("admin@kerservice.com").build();
        when(userService.userExists("admin@kerservice.com")).thenReturn(true);
        when(userService.getUserByEmailForService("admin@kerservice.com")).thenReturn(user);
        return user;
    }

    @Test
    @DisplayName("Adresse inconnue : meme message et un jeton de meme forme, sans erreur ni courriel")
    void anUnknownAddressLooksLikeAKnownOne() {
        when(userService.userExists("probe@elleaose.com")).thenReturn(false);
        when(userService.getUserByEmailForService("probe@elleaose.com")).thenThrow(new ResourceNotFoundException("absent"));
        when(mailGuard.decoyVerificationToken("probe@elleaose.com")).thenReturn("jeton-leurre");
        known();
        when(oneTimeTokenService.generateOneTimeToken(any())).thenReturn("jeton-vrai");

        OttResponse unknown = service.ottLogin("probe@elleaose.com");
        OttResponse existing = service.ottLogin("admin@kerservice.com");

        assertThat(unknown.getMessage()).isEqualTo(existing.getMessage());
        assertThat(unknown.getVerificationToken()).isEqualTo("jeton-leurre");
        assertThat(service.requestUnlockAccount("probe@elleaose.com").getVerificationToken()).isNotNull();
        assertThat(service.resendEmailVerification("probe@elleaose.com").getVerificationToken()).isNotNull();
        service.resetPassword("probe@elleaose.com");
        verify(passwordResetService, never()).generatePasswordResetToken(any(Users.class));
    }

    @Test
    @DisplayName("Reinitialisations repetees sur un compte : un seul lien par delai de garde")
    void aResetIsNotSentTwiceWithinTheCooldown() {
        Users user = known();
        when(mailGuard.resetRecentlySent(user)).thenReturn(false, true);

        service.resetPassword("admin@kerservice.com");
        service.resetPassword("admin@kerservice.com");

        verify(passwordResetService, org.mockito.Mockito.times(1)).generatePasswordResetToken(user);
    }

    @Test
    @DisplayName("Code demande deux fois de suite : pas de second courriel, le jeton de verification reste rendu")
    void aCodeIsNotSentTwiceWithinTheCooldown() {
        Users user = known();
        when(mailGuard.codeRecentlySent(user)).thenReturn(true);
        when(mailGuard.verificationToken(user)).thenReturn("jeton-vrai");

        assertThat(service.ottLogin("admin@kerservice.com").getVerificationToken()).isEqualTo("jeton-vrai");
        verify(oneTimeTokenService, never()).generateOneTimeToken(any());
    }
}
