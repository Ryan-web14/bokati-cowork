package com.sni.bokaticowork.core.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Chiffrement des donnees sensibles au repos et en transit interne (05/12/2026, lot S0-ter du plan
 * de securite) : texte des courriels enregistres et des messages de la file d'envoi. AES-256-GCM,
 * vecteur aleatoire par valeur, prefixe {@value #PREFIX}.
 *
 * <p>Cle : {@code app.security.data-encryption.key} (32 octets en base64, a poser dans
 * l'environnement), sinon derivee du secret {@code app.security.token-hash.secret}. Une valeur sans
 * prefixe (anterieure) est rendue telle quelle : la lecture reste possible pendant la conversion.</p>
 */
@Component
public class SensitiveDataCipher {

    public static final String PREFIX = "enc:v1:";
    private static final int IV_LENGTH = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile SensitiveDataCipher instance;

    private final SecretKeySpec key;

    public SensitiveDataCipher(@Value("${app.security.data-encryption.key:}") String configuredKey,
                               @Value("${app.security.token-hash.secret:}") String tokenSecret) {
        this.key = new SecretKeySpec(keyBytes(configuredKey, tokenSecret), "AES");
        instance = this;
    }

    /** Pour les convertisseurs JPA, crees hors de Spring. */
    public static SensitiveDataCipher current() {
        return instance;
    }

    private static byte[] keyBytes(String configured, String fallbackSecret) {
        try {
            if (configured != null && !configured.isBlank()) {
                byte[] decoded = Base64.getDecoder().decode(configured.trim());
                if (decoded.length == 32) {
                    return decoded;
                }
            }
            String seed = "donnees-sensibles:" + (fallbackSecret == null || fallbackSecret.isBlank() ? "bokati" : fallbackSecret);
            return MessageDigest.getInstance("SHA-256").digest(seed.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Cle de chiffrement illisible", ex);
        }
    }

    public boolean isEncrypted(String value) {
        return value != null && value.startsWith(PREFIX);
    }

    public String encrypt(String plain) {
        if (plain == null || isEncrypted(plain)) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted);
            return PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (Exception ex) {
            throw new IllegalStateException("Chiffrement impossible", ex);
        }
    }

    public String decrypt(String value) {
        if (value == null || !isEncrypted(value)) {
            return value;
        }
        try {
            byte[] all = Base64.getDecoder().decode(value.substring(PREFIX.length()));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, all, 0, IV_LENGTH));
            return new String(cipher.doFinal(all, IV_LENGTH, all.length - IV_LENGTH), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("Dechiffrement impossible", ex);
        }
    }
}
