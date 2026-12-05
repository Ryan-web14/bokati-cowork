package com.sni.bokaticowork.security.authentication.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Data
public class LoginResponse {
    String accessToken;
    String refreshToken;
    /** L'adresse a-t-elle ete verifiee · sinon l'espace client refusera, et il faut le dire ici. */
    Boolean emailVerified;
    /** Les roles portes par le jeton · vide tant que le compte n'a pas ete active. */
    java.util.List<String> roles;
    /** Lien a usage unique de creation du super-administrateur, seulement pour le compte invite (sinon absent). */
    String superAdminSetupUrl;
    /**
     * Redirection demandee par le serveur juste apres la connexion (absente le plus souvent). Le
     * frontend, s'il la recoit, y envoie le navigateur avant d'ouvrir le tableau de bord. Generique :
     * aujourd'hui, la creation du super-administrateur.
     */
    String redirectUrl;
    /** Espace de la session (05/12/2026) : STAFF (back-office) ou CLIENT (portail). */
    String space;
    /**
     * Mot de passe defini par un administrateur (05/12/2026) : le changer par
     * POST /auth/password/change avant toute autre action (les autres routes repondent 403
     * PASSWORD_CHANGE_REQUIRED).
     */
    Boolean passwordChangeRequired;
}
