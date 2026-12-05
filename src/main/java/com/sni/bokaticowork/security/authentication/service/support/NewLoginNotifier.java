package com.sni.bokaticowork.security.authentication.service.support;

import com.sni.bokaticowork.core.communication.mailService.baseService.DefaultEmailSender;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import com.sni.bokaticowork.security.admin.user.model.Users;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Courriel « nouvelle connexion » (05/12/2026, lot S0-ter du plan de securite) : quand un compte se
 * connecte depuis une adresse IP jamais vue pour lui sur la periode
 * ({@code app.security.new-login-alert.days}, 180), son titulaire est prevenu avec l'heure,
 * l'adresse, l'appareil et la marche a suivre. Rien pour une premiere connexion. Parametre
 * {@code app.security.new-login-alert.enabled} (vrai par defaut).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NewLoginNotifier {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    private final JdbcTemplate jdbc;
    private final DefaultEmailSender emailSender;

    private PlatformSettings settings;

    @Autowired(required = false)
    void setSettings(PlatformSettings settings) {
        this.settings = settings;
    }

    /** Appele apres l'enregistrement de la connexion reussie (l'evenement courant est donc compte). */
    public void afterLogin(Users user, String ip, String userAgent, String method) {
        try {
            if (user == null || ip == null || ip.isBlank() || user.getEmail() == null
                    || (settings != null && !settings.bool("app.security.new-login-alert.enabled", true))) {
                return;
            }
            int days = settings == null ? 180 : Math.max(1, settings.integer("app.security.new-login-alert.days", 180));
            Long previous = jdbc.queryForObject("""
                    SELECT count(*) FROM security_event
                    WHERE event_type = 'LOGIN_SUCCESS' AND user_id = ? AND created_at > now() - make_interval(days => ?)""",
                    Long.class, user.getId(), days);
            Long fromThisIp = jdbc.queryForObject("""
                    SELECT count(*) FROM security_event
                    WHERE event_type = 'LOGIN_SUCCESS' AND user_id = ? AND ip_address = ? AND created_at > now() - make_interval(days => ?)""",
                    Long.class, user.getId(), ip, days);
            // La connexion en cours est deja enregistree : une seule depuis cette adresse = adresse nouvelle,
            // et une seule en tout = premiere connexion, sans alerte.
            if (previous == null || previous <= 1 || fromThisIp == null || fromThisIp > 1) {
                return;
            }
            String name = user.getFirstname() == null || user.getFirstname().isBlank() ? "" : " " + user.getFirstname();
            String when = ZonedDateTime.now(ZoneId.of("Africa/Brazzaville")).format(WHEN);
            String html = """
                    <p>Bonjour%s,</p>
                    <p>Une connexion à votre compte vient d'avoir lieu depuis un appareil ou une adresse que nous ne connaissions pas.</p>
                    <ul>
                      <li>Date : %s (heure de Brazzaville)</li>
                      <li>Adresse IP : %s</li>
                      <li>Appareil : %s</li>
                      <li>Méthode : %s</li>
                    </ul>
                    <p><strong>Si c'est vous</strong>, vous n'avez rien à faire.</p>
                    <p><strong>Si ce n'est pas vous</strong>, changez tout de suite votre mot de passe avec « Mot de passe oublié », puis changez aussi
                    le mot de passe de votre messagerie : quelqu'un a pu lire le code de connexion qui vous a été envoyé. Prévenez notre équipe.</p>
                    """.formatted(HtmlUtils.htmlEscape(name), when, HtmlUtils.htmlEscape(ip),
                    HtmlUtils.htmlEscape(userAgent == null ? "inconnu" : userAgent.length() > 200 ? userAgent.substring(0, 200) : userAgent),
                    "ONE_TIME_CODE".equals(method) ? "code reçu par courriel" : "mot de passe");
            emailSender.sendHtmlEmail(user.getEmail(), "Nouvelle connexion à votre compte", html);
        } catch (Exception ex) {
            log.warn("Securite : alerte de nouvelle connexion non envoyee : {}", ex.getMessage());
        }
    }
}
