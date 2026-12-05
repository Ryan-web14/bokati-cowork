package com.sni.bokaticowork.security.authentication.service;

import com.sni.bokaticowork.core.communication.mailService.interfaces.OttMailService;
import com.sni.bokaticowork.security.admin.user.model.Users;
import com.sni.bokaticowork.security.authentication.model.OneTimeToken;
import com.sni.bokaticowork.security.authentication.repository.OneTimeTokenRepository;
import com.sni.bokaticowork.security.authentication.service.implementation.OneTimeTokenServiceImpl;
import com.sni.bokaticowork.security.service.tokenService.implementation.JWTService;
import com.sni.bokaticowork.security.service.tokenService.interfaces.TokenHashService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lot S0-ter : le code n'est jamais garde en clair ; il se verifie contre le compte, cinq essais au plus. */
class OneTimeCodeStorageTest {

    private final OneTimeTokenRepository repository = mock(OneTimeTokenRepository.class);
    private final OttMailService mail = mock(OttMailService.class);
    private final JWTService jwt = mock(JWTService.class);
    private final TokenHashService hash = new TokenHashService() {
        @Override
        public String hash(String raw) {
            return "h(" + raw + ")";
        }

        @Override
        public boolean matches(String raw, String stored) {
            return hash(raw).equals(stored);
        }
    };
    private final OneTimeTokenServiceImpl service = new OneTimeTokenServiceImpl(repository, mail, jwt, hash);

    {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "expiration", 900_000L);
    }
    private final Users user = Users.builder().id(7L).email("sara@elleaose.com").build();

    @Test
    @DisplayName("Seule l'empreinte du code est enregistree, le code part par courriel")
    void onlyTheFingerprintIsStored() {
        ArgumentCaptor<OneTimeToken> saved = ArgumentCaptor.forClass(OneTimeToken.class);
        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);

        service.generateOneTimeToken(user);

        verify(repository).save(saved.capture());
        verify(mail).sendOneTimeTokenMail(any(), sent.capture());
        assertThat(saved.getValue().getToken()).isEqualTo("h(ott:7:" + sent.getValue() + ")").doesNotContain("ott:7:" + sent.getValue() + "x");
        assertThat(saved.getValue().getToken()).isNotEqualTo(sent.getValue());
    }

    @Test
    @DisplayName("Code d'un autre compte ou faux : refuse ; cinq essais faux invalident le code")
    void wrongCodesAreCountedAndTheCodeDies() {
        OneTimeToken stored = OneTimeToken.builder().users(user).token("h(ott:7:123456)").createdAt(Instant.now())
                .expiredAt(Instant.now().plusSeconds(600)).build();
        when(jwt.extractEmail(anyString())).thenReturn("sara@elleaose.com");
        when(repository.findFirstByUsers_EmailIgnoreCaseAndIsUsedFalseOrderByCreatedAtDesc("sara@elleaose.com")).thenReturn(Optional.of(stored));

        for (int i = 0; i < 5; i++) {
            assertThat(service.validateOneTimeToken("000000", "jeton").get(true)).isNull();
        }
        assertThat(stored.isUsed()).isTrue();
        assertThat(service.validateOneTimeToken("123456", "jeton").get(true)).isNull();
    }

    @Test
    @DisplayName("Bon code du compte du jeton : accepte une seule fois")
    void theRightCodeWorksOnce() {
        OneTimeToken stored = OneTimeToken.builder().users(user).token("h(ott:7:123456)").createdAt(Instant.now())
                .expiredAt(Instant.now().plusSeconds(600)).build();
        when(jwt.extractEmail(anyString())).thenReturn("sara@elleaose.com");
        when(repository.findFirstByUsers_EmailIgnoreCaseAndIsUsedFalseOrderByCreatedAtDesc("sara@elleaose.com")).thenReturn(Optional.of(stored));

        assertThat(service.validateOneTimeToken("123456", "jeton").get(true)).isEqualTo("sara@elleaose.com");
        assertThat(stored.isUsed()).isTrue();
    }
}
