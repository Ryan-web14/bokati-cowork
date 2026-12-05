package com.sni.bokaticowork.core.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Lot S0-ter : texte des courriels chiffre au repos et dans la file d'envoi. */
class SensitiveDataCipherTest {

    private final SensitiveDataCipher cipher = new SensitiveDataCipher("", "secret-de-test");

    @Test
    @DisplayName("Chiffre puis dechiffre ; le texte chiffre ne contient plus le code ; une valeur ancienne en clair reste lisible")
    void roundTripAndLegacy() {
        String mail = "<p>Votre code : 482913</p>";

        String stored = cipher.encrypt(mail);

        assertThat(stored).startsWith(SensitiveDataCipher.PREFIX).doesNotContain("482913");
        assertThat(cipher.decrypt(stored)).isEqualTo(mail);
        assertThat(cipher.encrypt(mail)).isNotEqualTo(stored);
        assertThat(cipher.decrypt("ancien texte")).isEqualTo("ancien texte");
        assertThat(cipher.encrypt(stored)).isEqualTo(stored);
    }
}
