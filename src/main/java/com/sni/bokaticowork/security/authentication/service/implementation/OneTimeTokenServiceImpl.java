package com.sni.bokaticowork.security.authentication.service.implementation;


import org.springframework.beans.factory.annotation.Autowired;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import com.sni.bokaticowork.core.communication.mailService.interfaces.OttMailService;
import com.sni.bokaticowork.core.generator.verification.GeneratorOfVerificationCode;
import com.sni.bokaticowork.security.admin.user.model.Users;
import com.sni.bokaticowork.security.authentication.model.OneTimeToken;
import com.sni.bokaticowork.security.authentication.repository.OneTimeTokenRepository;
import com.sni.bokaticowork.security.authentication.service.interfaces.OneTimeTokenService;
import com.sni.bokaticowork.security.service.tokenService.implementation.JWTService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

@RequiredArgsConstructor
@Service
@Slf4j
public class OneTimeTokenServiceImpl implements OneTimeTokenService {

    private final OneTimeTokenRepository ottRepo;
    private final OttMailService mailService;
    private final JWTService jwtService;
    private final com.sni.bokaticowork.security.service.tokenService.interfaces.TokenHashService tokenHash;

    /** Essais faux sur un meme code avant son invalidation (05/12/2026). */
    static final int MAX_ATTEMPTS = 5;

    /** Empreinte d'un code : liee au compte, pour qu'un meme code a deux comptes ne se confonde pas. */
    private String fingerprint(String code, Long userId) {
        return tokenHash.hash("ott:" + userId + ":" + (code == null ? "" : code.trim()));
    }

    @Value("${app.security.one-time-token.expiration-ms:900000}")
    private Long expiration;

    private PlatformSettings platformSettings;

    @Autowired(required = false)
    void setPlatformSettings(PlatformSettings platformSettings) {
        this.platformSettings = platformSettings;
    }

    private static final String EXPIRATION_KEY = "app.security.one-time-token.expiration-ms";

    private Long expiration() {
        return platformSettings == null ? expiration : Long.valueOf(platformSettings.number(EXPIRATION_KEY, expiration));
    }


    @Override
    @Transactional
    public String generateOneTimeToken(Users user) {
        ottRepo.invalidateAllTokensForUser(user.getId());
        String token = GeneratorOfVerificationCode.generateVerificationCode(6);
        Long expiration = expiration();
        OneTimeToken ott = OneTimeToken.builder()
                .users(user)
                .isUsed(false)
                .createdAt(Instant.now())
                // Seule l'empreinte est gardee : ni la base ni le back-office ne lisent le code.
                .token(fingerprint(token, user.getId()))
                .codeEncrypted(token)
                .expiration(expiration)
                .expiredAt(Instant.now().plusMillis(expiration))
                .build();
        ottRepo.save(ott);
        mailService.sendOneTimeTokenMail(user, token);

        return jwtService.generateVerificationToken(user, "VerificationSession");
    }

    @Override
    @Transactional
    public Map<Boolean, String> validateOneTimeToken(String token, String verificationToken) {


        // 05/12/2026 : le code se verifie contre le dernier code du compte designe par le jeton de
        // verification, et non plus par une recherche globale du code (deux comptes pouvaient avoir
        // le meme). Cinq essais faux invalident le code.
        String email = jwtService.extractEmail(verificationToken);
        if (email == null || email.isBlank()) {
            return Map.of(false, "");
        }
        java.util.Optional<OneTimeToken> found = ottRepo.findFirstByUsers_EmailIgnoreCaseAndIsUsedFalseOrderByCreatedAtDesc(email);
        if (found.isEmpty()) {
            return Map.of(false, "");
        }
        OneTimeToken ott = found.get();
        if (ott.getExpiredAt() == null || ott.getExpiredAt().isBefore(Instant.now()) || ott.getAttempts() >= MAX_ATTEMPTS) {
            ott.setUsed(true);
            ottRepo.save(ott);
            return Map.of(false, "");
        }
        if (token == null || !tokenHash.matches("ott:" + ott.getUsers().getId() + ":" + token.trim(), ott.getToken())) {
            ott.setAttempts(ott.getAttempts() + 1);
            if (ott.getAttempts() >= MAX_ATTEMPTS) {
                ott.setUsed(true);
                log.warn("Code a usage unique invalide apres {} essais faux pour {}", MAX_ATTEMPTS, email);
            }
            ottRepo.save(ott);
            return Map.of(false, "");
        }

        ott.setUsed(true);
        ottRepo.save(ott);
        return Map.of(true, email);
    }

    @Override
    public void deleteOneTimeToken(String token) {
        ottRepo.deleteByToken(token);
    }
}
