package com.sni.bokaticowork.core.audit.security;

/** Types d'evenements de securite (lot A2). */
public enum SecurityEventType {
    /** Connexion reussie (mot de passe ou code a usage unique, detail {@code method}). */
    LOGIN_SUCCESS,
    /** Echec de connexion : identifiants faux, compte inconnu ou desactive (detail {@code reason}). */
    LOGIN_FAILURE,
    /** Connexion refusee : compte verrouille. */
    LOGIN_REFUSED_LOCKED,
    /** Connexion a l'espace d'administration refusee : compte sans role d'equipe. */
    LOGIN_REFUSED_BACK_OFFICE,
    /** Compte verrouille apres trop d'echecs (detail {@code lockedUntil}). */
    ACCOUNT_LOCKED,
    /** Compte deverrouille (detail {@code by} : soi-meme, administrateur, reinitialisation). */
    ACCOUNT_UNLOCKED,
    /** Jeton de rafraichissement deja utilise presente de nouveau : toutes les sessions sont fermees. */
    REFRESH_TOKEN_REUSE,
    LOGOUT,
    /** Session fermee par un administrateur (detail {@code sessionId}, {@code reason}). */
    SESSION_REVOKED,
    PASSWORD_RESET_REQUESTED,
    PASSWORD_RESET_COMPLETED,
    PASSWORD_RESET_BY_ADMIN,
    /** Refus d'acces (403) a une route. */
    ACCESS_DENIED,
    /** Trop de requetes (429). */
    RATE_LIMITED,
    /** Code, reinitialisation ou deverrouillage demande pour une adresse sans compte (05/12/2026). */
    UNKNOWN_ACCOUNT_REQUEST,
    /** Courriel de code ou de reinitialisation non envoye : demande trop proche de la precedente. */
    ACCOUNT_MAIL_THROTTLED,
    /** Lot S4a : adresse IP bloquee automatiquement (detail {@code score}, {@code until}) ou a la main. */
    IP_BLOCKED,
    /** Lot S4a, mode observation : l'adresse IP aurait ete bloquee (detail {@code score}). */
    IP_BLOCK_PROPOSED,
    /** Lot S4a : blocage leve par un administrateur. */
    IP_UNBLOCKED,
    /** Lot S4a : requete de balayage ou d'injection (detail {@code kind} : SCAN ou INJECTION). */
    SUSPICIOUS_REQUEST,
    /** Lot S4a : piece publique demandee sans cle valable (/verify), signe d'enumeration. */
    PUBLIC_REFERENCE_PROBE,
    /** Code a usage unique affiche au support (detail {@code account}, {@code reason}). */
    CODE_REVEALED
}
