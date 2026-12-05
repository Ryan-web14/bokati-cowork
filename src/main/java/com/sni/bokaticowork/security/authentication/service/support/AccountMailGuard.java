package com.sni.bokaticowork.security.authentication.service.support;

import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import com.sni.bokaticowork.security.admin.user.model.Users;
import com.sni.bokaticowork.security.authentication.repository.OneTimeTokenRepository;
import com.sni.bokaticowork.security.service.tokenService.implementation.JWTService;
import com.sni.bokaticowork.security.repository.PasswordResetTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * Routes publiques qui envoient un courriel a un compte (05/12/2026, lot S0-bis du plan de securite).
 *
 * <ul>
 *   <li><b>Rien ne revele un compte</b> : pour une adresse inconnue, la route repond comme pour une
 *   adresse connue, avec un jeton de verification de meme forme (signe, au nom de l'adresse
 *   demandee) mais qui ne correspond a aucun code. Avant, ces routes repondaient 404, ou un jeton
 *   nul, ce qui confirmait l'existence du compte.</li>
 *   <li><b>Pas de harcelement par courriel</b> : un meme compte recoit au plus un code toutes les
 *   {@code app.security.one-time-token.cooldown-seconds} secondes (60) et un lien de
 *   reinitialisation toutes les {@code app.security.password-reset.cooldown-seconds} (900). Une
 *   demande trop proche est ignoree en silence ; le code deja envoye reste valable.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class AccountMailGuard {

    static final String OTT_COOLDOWN_KEY = "app.security.one-time-token.cooldown-seconds";
    static final String RESET_COOLDOWN_KEY = "app.security.password-reset.cooldown-seconds";
    static final int DEFAULT_OTT_COOLDOWN = 60;
    static final int DEFAULT_RESET_COOLDOWN = 900;

    private final OneTimeTokenRepository oneTimeTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final JWTService jwtService;

    private PlatformSettings settings;

    @Autowired(required = false)
    void setSettings(PlatformSettings settings) {
        this.settings = settings;
    }

    /** Vrai si un code a deja ete envoye a ce compte pendant le delai de garde. */
    public boolean codeRecentlySent(Users user) {
        return user != null && oneTimeTokens.findFirstByUsers_IdOrderByCreatedAtDesc(user.getId())
                .map(token -> recent(token.getCreatedAt(), seconds(OTT_COOLDOWN_KEY, DEFAULT_OTT_COOLDOWN)))
                .orElse(false);
    }

    /** Vrai si un lien de reinitialisation a deja ete envoye a ce compte pendant le delai de garde. */
    public boolean resetRecentlySent(Users user) {
        return user != null && resetTokens.findFirstByUser_IdOrderByCreatedAtDesc(user.getId())
                .map(token -> recent(token.getCreatedAt(), seconds(RESET_COOLDOWN_KEY, DEFAULT_RESET_COOLDOWN)))
                .orElse(false);
    }

    /** Jeton de verification d'un compte (sans envoyer de code). */
    public String verificationToken(Users user) {
        return jwtService.generateVerificationToken(user, "VerificationSession");
    }

    /** Jeton de meme forme pour une adresse sans compte : il ne correspond a aucun code. */
    public String decoyVerificationToken(String email) {
        Users decoy = new Users();
        decoy.setEmail(email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
        return jwtService.generateVerificationToken(decoy, "VerificationSession");
    }

    private int seconds(String key, int fallback) {
        return settings == null ? fallback : Math.max(0, settings.integer(key, fallback));
    }

    private static boolean recent(Instant createdAt, int seconds) {
        return createdAt != null && seconds > 0 && createdAt.plus(Duration.ofSeconds(seconds)).isAfter(Instant.now());
    }
}
