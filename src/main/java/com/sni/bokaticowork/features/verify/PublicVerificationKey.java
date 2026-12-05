package com.sni.bokaticowork.features.verify;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Cle de verification publique d'une piece sans signature fiscale (recu de paiement, piece de
 * fonds), portee par son QR code (05/12/2026, lot S0-bis du plan de securite).
 *
 * <p>Les numeros se suivent et se devinent : sans cle, la page de verification ne doit rien dire,
 * pas meme que le numero existe. La cle est le debut (16 caracteres hexadecimaux, 64 bits) d'un
 * HMAC-SHA256 du type et du numero, calcule avec le secret {@code app.security.token-hash.secret} :
 * elle ne se devine pas et ne se fabrique pas sans le serveur.</p>
 */
@Component
public class PublicVerificationKey {

    public static final int LENGTH = 16;

    private final byte[] secret;

    @org.springframework.beans.factory.annotation.Autowired
    public PublicVerificationKey(@Value("${app.security.token-hash.secret:}") String secret,
                                 @Value("${app.security.jwt.secret:}") String jwtSecret) {
        // Jamais de constante publique : sans secret de hachage, le secret des jetons sert de cle.
        String key = secret != null && !secret.isBlank() ? secret : jwtSecret;
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("app.security.token-hash.secret (TOKEN_HASH_SECRET) doit etre renseigne");
        }
        this.secret = ("verification:" + key).getBytes(StandardCharsets.UTF_8);
    }

    /** Pour les tests. */
    public PublicVerificationKey(String secret) {
        this(secret, null);
    }

    /** Cle d'une piece : {@code kind} vaut par exemple « receipt » ou « voucher ». */
    public String of(String kind, String number) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] digest = mac.doFinal((kind + ":" + (number == null ? "" : number.trim())).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, LENGTH);
        } catch (Exception ex) {
            throw new IllegalStateException("Cle de verification indisponible", ex);
        }
    }

    /** La cle fournie est-elle celle de la piece ? Comparaison a temps constant. */
    public boolean matches(String kind, String number, String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        String expected = of(kind, number);
        String provided = candidate.trim().toLowerCase(Locale.ROOT);
        if (provided.length() != expected.length()) {
            return false;
        }
        int difference = 0;
        for (int i = 0; i < expected.length(); i++) {
            difference |= expected.charAt(i) ^ provided.charAt(i);
        }
        return difference == 0;
    }
}
