package com.sni.bokaticowork.security.ratelimit;

import org.springframework.beans.factory.annotation.Autowired;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * L'adresse du client · celle qu'on ne peut pas se choisir soi-meme.
 *
 * <p>Le plafond de requetes etait indexe sur la <b>premiere</b> valeur de {@code X-Forwarded-For}.
 * Or cet en-tete est construit de gauche a droite au fil des relais : la partie gauche est ce que
 * l'appelant a envoye, donc ce qu'il a choisi. Il suffisait d'ajouter
 * {@code X-Forwarded-For: <au hasard>} a chaque requete pour obtenir un compteur neuf a chaque
 * fois · ce qui annulait tous les plafonds, celui du login compris, pour qui le savait.</p>
 *
 * <p>Ce sont les valeurs de <b>droite</b> qui sont dignes de foi : chacune a ete ajoutee par un
 * relais, et seuls les notres le sont. En connaissant leur nombre, on sait exactement quelle
 * position lire · les valeurs forgees se retrouvent a gauche et sont ignorees.</p>
 *
 * <p>Sur Heroku, un seul relais s'interpose · c'est la valeur par defaut.</p>
 */
@Component
public class ClientIpResolver {

    private static final String UNKNOWN = "unknown";

    /**
     * Combien de relais de confiance s'interposent devant l'application.
     *
     * <p>Zero signifie « aucun » · l'en-tete est alors entierement ignore, parce que personne
     * d'autre que l'appelant ne peut l'avoir ecrit.</p>
     */
    @Value("${app.security.rate-limit.trusted-proxy-count:1}")
    private int trustedProxyCount;

    private PlatformSettings platformSettings;

    @Autowired(required = false)
    void setPlatformSettings(PlatformSettings platformSettings) {
        this.platformSettings = platformSettings;
    }

    private static final String TRUSTED_PROXY_COUNT_KEY = "app.security.rate-limit.trusted-proxy-count";

    private int trustedProxyCount() {
        return platformSettings == null ? trustedProxyCount
                : platformSettings.integer(TRUSTED_PROXY_COUNT_KEY, trustedProxyCount);
    }

    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return UNKNOWN;
        }
        int trustedProxyCount = trustedProxyCount();
        String direct = StringUtils.hasText(request.getRemoteAddr()) ? request.getRemoteAddr() : UNKNOWN;
        if (trustedProxyCount <= 0) {
            return direct;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (!StringUtils.hasText(forwarded)) {
            return direct;
        }
        String resolved = fromForwardedChain(forwarded, trustedProxyCount, direct);
        return behindCloudflare(request, resolved);
    }

    /**
     * Cloudflare devant l'application (lot S4a, 05/12/2026, parametre
     * {@code app.security.client-ip.cloudflare}, coupe par defaut) : l'adresse lue dans la chaine
     * est celle d'un serveur de Cloudflare, partage par tous les clients. Seulement dans ce cas,
     * l'adresse reelle est {@code CF-Connecting-IP}. Une requete qui ne vient pas d'une adresse de
     * Cloudflare garde l'adresse lue : l'en-tete, qu'elle peut forger, est ignore.
     */
    String behindCloudflare(HttpServletRequest request, String resolved) {
        if (platformSettings == null || !platformSettings.bool(CLOUDFLARE_KEY, false)) {
            return resolved;
        }
        String header = request.getHeader("CF-Connecting-IP");
        if (!StringUtils.hasText(header) || !fromCloudflare(resolved)) {
            return resolved;
        }
        String candidate = header.trim();
        return candidate.matches("^[0-9a-fA-F:.]{3,45}$") ? candidate : resolved;
    }

    private static final String CLOUDFLARE_KEY = "app.security.client-ip.cloudflare";

    /** Plages publiees par Cloudflare (https://www.cloudflare.com/ips/). */
    static final java.util.List<String> CLOUDFLARE_RANGES = java.util.List.of(
            "173.245.48.0/20", "103.21.244.0/22", "103.22.200.0/22", "103.31.4.0/22", "141.101.64.0/18", "108.162.192.0/18",
            "190.93.240.0/20", "188.114.96.0/20", "197.234.240.0/22", "198.41.128.0/17", "162.158.0.0/15", "104.16.0.0/13",
            "104.24.0.0/14", "172.64.0.0/13", "131.0.72.0/22",
            "2400:cb00::/32", "2606:4700::/32", "2803:f800::/32", "2405:b500::/32", "2405:8100::/32", "2a06:98c0::/29", "2c0f:f248::/32");

    private static final java.util.List<org.springframework.security.web.util.matcher.IpAddressMatcher> CLOUDFLARE =
            CLOUDFLARE_RANGES.stream().map(org.springframework.security.web.util.matcher.IpAddressMatcher::new).toList();

    static boolean fromCloudflare(String ip) {
        if (!StringUtils.hasText(ip) || !ip.trim().matches("^[0-9a-fA-F:.]{3,45}$")) {
            return false;
        }
        for (var matcher : CLOUDFLARE) {
            try {
                if (matcher.matches(ip.trim())) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // famille d'adresse differente
            }
        }
        return false;
    }

    /**
     * La position a lire dans la chaine · {@code trustedProxyCount} rangs depuis la droite.
     *
     * <p>Un relais ajoute l'adresse du pair dont il a recu la requete. Avec un seul relais de
     * confiance, l'adresse reelle est donc la derniere de la chaine · tout ce qui la precede a ete
     * fourni par l'appelant. Une chaine plus courte que le nombre de relais annonces signifie que
     * la configuration ne correspond pas a la realite : on retombe sur l'adresse du pair direct,
     * qui ne se falsifie pas.</p>
     */
    static String fromForwardedChain(String forwarded, int trustedProxyCount, String fallback) {
        String[] entries = forwarded.split(",");
        int index = entries.length - trustedProxyCount;
        if (index < 0 || index >= entries.length) {
            return fallback;
        }
        String candidate = entries[index].trim();
        return StringUtils.hasText(candidate) ? candidate : fallback;
    }
}
