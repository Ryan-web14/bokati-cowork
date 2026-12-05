package com.sni.bokaticowork.security.service.tokenService.implementation;

import org.springframework.beans.factory.annotation.Autowired;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import com.sni.bokaticowork.security.admin.user.model.UserPrincipal;
import com.sni.bokaticowork.security.admin.user.model.Users;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

@Service
public class JWTService {

    private static final String CLAIM_SESSION_ID = "sessionId";
    private static final String CLAIM_ROLES = "roles";
    private static final String CLAIM_TYPE = "type";
    /** Espace de la session (05/12/2026) : STAFF (back-office) ou CLIENT (portail). */
    private static final String CLAIM_SPACE = "space";
    public static final String SPACE_STAFF = "STAFF";
    public static final String SPACE_CLIENT = "CLIENT";

    private static final String TOKEN_TYPE_ACCESS = "access";
    private static final String TOKEN_TYPE_REFRESH = "refresh";
    private static final String TOKEN_TYPE_VERIFICATION = "verification";
    private static final int MIN_HMAC_KEY_BYTES = 32;

    /**
     * Le secret de signature · aucune valeur par defaut, volontairement.
     *
     * <p>Un secret ecrit en dur ici valait pour toute instance qui ne le surchargeait pas,
     * et quiconque avait lu le depot pouvait forger un jeton avec les roles de son choix.
     * Sans valeur de repli, une instance mal configuree ne demarre pas · c est le seul
     * comportement acceptable pour une cle de signature.</p>
     */
    @Value("${app.security.jwt.secret}")
    private String secret;

    /**
     * Quinze minutes · la valeur annoncee par la documentation, et desormais celle du code.
     *
     * <p>Le defaut etait de 90 000 000 ms, soit vingt-cinq heures, avec un commentaire disant de
     * remettre 900 000. Toute instance qui ne surchargeait pas ce reglage delivrait donc des
     * jetons exploitables une journee entiere en cas de vol.</p>
     */
    @Value("${app.security.jwt.access-token-expiration-ms:900000}")
    private long accessTokenExpiration;

    @Value("${app.security.jwt.refresh-token-expiration-ms:604800000}")
    private long refreshTokenExpiration;

    @Value("${app.security.jwt.verification-token-expiration-ms:900000}")
    private long verificationTokenExpiration;

    private PlatformSettings platformSettings;

    @Autowired(required = false)
    void setPlatformSettings(PlatformSettings platformSettings) {
        this.platformSettings = platformSettings;
    }

    private static final String ACCESS_EXPIRATION_KEY = "app.security.jwt.access-token-expiration-ms";
    private static final String REFRESH_EXPIRATION_KEY = "app.security.jwt.refresh-token-expiration-ms";
    private static final String VERIFICATION_EXPIRATION_KEY = "app.security.jwt.verification-token-expiration-ms";

    private long accessTokenExpiration() {
        return platformSettings == null ? accessTokenExpiration
                : platformSettings.number(ACCESS_EXPIRATION_KEY, accessTokenExpiration);
    }

    /** Duree de vie du jeton de rafraichissement, relue a chaque appel. */
    public long getRefreshTokenExpiration() {
        return platformSettings == null ? refreshTokenExpiration
                : platformSettings.number(REFRESH_EXPIRATION_KEY, refreshTokenExpiration);
    }

    private long verificationTokenExpiration() {
        return platformSettings == null ? verificationTokenExpiration
                : platformSettings.number(VERIFICATION_EXPIRATION_KEY, verificationTokenExpiration);
    }

    public String generateAccesToken(Users user, String sessionId) {
        return generateAccessToken(user, sessionId);
    }

    public String generateAccessToken(Users user, String sessionId) {
        return buildAccessToken(user, sessionId, SPACE_CLIENT);
    }

    /** Jeton d'acces d'un espace : seul un jeton STAFF ouvre l'API d'administration. */
    public String generateAccessToken(Users user, String sessionId, String space) {
        return buildAccessToken(user, sessionId, SPACE_STAFF.equals(space) ? SPACE_STAFF : SPACE_CLIENT);
    }

    /** Espace porte par un jeton d'acces ; un jeton sans espace (avant le 05/12/2026) vaut CLIENT. */
    public String extractSpace(String token) {
        Claims claims = extractAllClaims(token);
        Object space = claims.get(CLAIM_SPACE);
        return SPACE_STAFF.equals(space) ? SPACE_STAFF : SPACE_CLIENT;
    }

    public String generateRefreshToken(Users user, String sessionId) {
        return buildSimpleToken(user, sessionId, getRefreshTokenExpiration(), TOKEN_TYPE_REFRESH);
    }

    public String generateVerificationToken(Users user, String sessionId) {
        return buildSimpleToken(user, sessionId, verificationTokenExpiration(), TOKEN_TYPE_VERIFICATION);
    }

    public boolean isTokenExpired(String token) {
        return extractAllClaims(token).getExpiration().before(new Date());
    }

    public boolean isTokenValid(String token, Users user) {
        String email = extractEmail(token);
        return email.equalsIgnoreCase(user.getEmail()) && !isTokenExpired(token);
    }

    public boolean isAccessToken(String token) {
        return TOKEN_TYPE_ACCESS.equals(extractTokenType(token));
    }

    public boolean isRefreshToken(String token) {
        return TOKEN_TYPE_REFRESH.equals(extractTokenType(token));
    }

    public boolean isVerificationToken(String token) {
        return TOKEN_TYPE_VERIFICATION.equals(extractTokenType(token));
    }

    public String extractEmail(String token) {
        Claims claims = extractAllClaims(token);
        validateNotExpired(claims);
        return claims.getSubject();
    }

    public String extractSessionId(String token) {
        Claims claims = extractAllClaims(token);
        validateNotExpired(claims);

        Object sessionId = claims.get(CLAIM_SESSION_ID);

        if (sessionId == null) {
            throw new JwtException("Session identifier missing from token");
        }

        return sessionId.toString();
    }

    public String extractTokenType(String token) {
        Claims claims = extractAllClaims(token);
        validateNotExpired(claims);

        Object type = claims.get(CLAIM_TYPE);

        if (type == null) {
            throw new JwtException("Token type missing from token");
        }

        return type.toString();
    }

    @SuppressWarnings("unchecked")
    public List<String> extractRoles(String token) {
        Claims claims = extractAllClaims(token);
        validateNotExpired(claims);

        Object roles = claims.get(CLAIM_ROLES);

        if (roles == null) {
            return List.of();
        }

        if (!(roles instanceof List<?> rawRoles)) {
            throw new JwtException("Invalid roles claim format");
        }

        return rawRoles.stream()
                .map(Object::toString)
                .toList();
    }

    private Claims extractAllClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new JwtException("Invalid JWT token", ex);
        }
    }

    private String buildAccessToken(Users user, String sessionId, String space) {
        Date now = new Date();
        Date expirationDate = new Date(now.getTime() + accessTokenExpiration());

        UserPrincipal principal = new UserPrincipal(user);

        return Jwts.builder()
                .subject(user.getEmail())
                .claim(CLAIM_SESSION_ID, sessionId)
                .claim(CLAIM_TYPE, TOKEN_TYPE_ACCESS)
                .claim(CLAIM_SPACE, space)
                .claim(CLAIM_ROLES, principal.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .toList())
                .issuedAt(now)
                .expiration(expirationDate)
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * Utilisé pour refresh token et verification token.
     * Ces tokens doivent rester légers : email + sessionId + type + dates.
     * Pas de roles/permissions ici.
     */
    private String buildSimpleToken(
            Users user,
            String sessionId,
            long expiration,
            String tokenType
    ) {
        Date now = new Date();
        Date expirationDate = new Date(now.getTime() + expiration);

        return Jwts.builder()
                .subject(user.getEmail())
                .claim(CLAIM_SESSION_ID, sessionId)
                .claim(CLAIM_TYPE, tokenType)
                .issuedAt(now)
                .expiration(expirationDate)
                .signWith(getSigningKey())
                .compact();
    }

    private void validateNotExpired(Claims claims) {
        if (claims.getExpiration().before(new Date())) {
            throw new JwtException("Token is expired");
        }
    }

    private SecretKey getSigningKey() {
        byte[] keyBytes = secret == null ? new byte[0] : secret.trim().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length >= MIN_HMAC_KEY_BYTES) {
            return Keys.hmacShaKeyFor(keyBytes);
        }
        if (keyBytes.length == 0) {
            throw new IllegalStateException("JWT secret must not be empty");
        }
        return Keys.hmacShaKeyFor(sha256(keyBytes));
    }

    private byte[] sha256(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is not available", ex);
        }
    }
}
