package com.sni.bokaticowork.core.audit.security;

import java.util.Map;

/**
 * Ecoute des evenements de securite enregistres (lot S4a) : la detection d'attaque en tire le score
 * de chaque adresse IP. Appele apres l'enregistrement, jamais bloquant pour l'operation.
 */
public interface SecurityEventListener {

    void onSecurityEvent(SecurityEventType type, String ipAddress, String login, Long userId, Map<String, Object> details);
}
