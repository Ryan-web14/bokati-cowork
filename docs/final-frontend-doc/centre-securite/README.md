# Centre de sécurité : un seul module du back-office

> Module frontend rédigé (05/12/2026). Il réunit tout ce qui touche à la sécurité des comptes et des accès. Les routes sont générées dans [securite](../securite/routes.md) (préfixe `/sni/api/v1/admin/security`) et dans [socle](../socle/routes.md) (`/admin/audit/security-events`, alertes). Plan : `docs/backend/plan-securite/README.md`.

## Accès au module

- **Jeton du back-office obligatoire** : connexion par `POST /sni/api/v1/auth/admin/login` ([séparation équipe et clients](../securite/separation-equipe-clients.md)). Un jeton du portail reçoit `403` partout ici.
- **Droits** :
  - `SECURITY:READ` pour voir ;
  - `SECURITY:MANAGE` pour agir ;
  - `SECURITY:REVEAL_CODE` pour afficher un code ;
  - `SYSTEM:AUDIT` pour les événements et les alertes ;
  - `SYSTEM:USERS` pour la fiche d'un compte.

  Le super-administrateur et les administrateurs les ont tous. Masquer les onglets et boutons d'après les droits du jeton (`roles` de la connexion).
- **Erreurs communes** :
  - `403 ACCESS_BLOCKED` : adresse IP bloquée ;
  - `403` : droit manquant, ou jeton du portail ;
  - `403 PASSWORD_CHANGE_REQUIRED` : voir [écran 6](#6-changement-de-mot-de-passe-exigé).

## Onglets

| # | Onglet | Routes | Doc détaillée |
|---|---|---|---|
| 1 | Tableau de bord | `GET /admin/security/overview` | ci-dessous |
| 2 | Adresses IP | `/admin/security/ip/...` | [protection-des-comptes §5 et §6](../securite/protection-des-comptes.md#6-écrans-de-sécurité-des-adresses-ip-back-office) |
| 3 | Sessions ouvertes | `/admin/security/sessions...` | ci-dessous |
| 4 | Comptes : Équipe et Clients | `/admin/users?kind=...`, `/admin/security/users/{userCode}/...` | ci-dessous, et [séparation](../securite/separation-equipe-clients.md) |
| 5 | Codes à usage unique | `/admin/security/one-time-tokens...` | [protection-des-comptes §8](../securite/protection-des-comptes.md#affichage-contrôlé-dun-code) |
| 6 | Journal de sécurité | `GET /admin/audit/security-events` | [evenements-et-sessions.md](../securite/evenements-et-sessions.md) |
| 7 | Alertes de sécurité | alertes du centre d'audit | [audit](../audit/README.md) |
| 8 | Paramètres | `GET/PUT /admin/settings?domain=SECURITY` | [protection-des-comptes §9](../securite/protection-des-comptes.md#9-paramètres) |

## 1. Tableau de bord

`GET /sni/api/v1/admin/security/overview` renvoie un objet de compteurs. Afficher une tuile par compteur, chaque tuile cliquable vers l'onglet concerné :

| Clé | Tuile | Lien |
|---|---|---|
| `failedLogins24h` | Échecs de connexion (24 h) | Journal filtré `type=LOGIN_FAILURE` |
| `successfulLogins24h` | Connexions réussies (24 h) | Journal `type=LOGIN_SUCCESS` |
| `lockedAccounts` | Comptes verrouillés | Comptes, filtre `locked=true` |
| `activeIpBlocks`, `ipBlocks24h` | Adresses bloquées (dont les dernières 24 h) | Adresses IP |
| `openStaffSessions`, `openClientSessions` | Sessions ouvertes, équipe et clients | Sessions |
| `codesRevealed24h` | Codes affichés au support (24 h) | Journal `type=CODE_REVEALED` |
| `suspiciousRequests24h` | Requêtes suspectes (24 h) | Journal `type=SUSPICIOUS_REQUEST` |
| `openSecurityAlerts` | Alertes ouvertes | Alertes |
| `staffWithPasswordToChange` | Mots de passe à changer (équipe) | Comptes Équipe |

Mettre en évidence en rouge : `openSecurityAlerts > 0`, `ipBlocks24h > 0`, `codesRevealed24h > 0`.

Ajouter un bouton **« Fermeture d'urgence »** (voir 3), réservé à `SECURITY:MANAGE`.

## 3. Sessions ouvertes

`GET /sni/api/v1/admin/security/sessions?space=STAFF|CLIENT&search=&page=0&size=50` liste les sessions ouvertes, de la plus récemment active à la plus ancienne.

Chaque ligne porte :
- la session : `sessionId`, `space` (`STAFF` ou `CLIENT`) ;
- le compte : `userCode`, `email`, `firstname`, `lastname` ;
- le cycle de vie : `createdAt`, `lastAccessAt` (dernière activité), `expiresAt` ;
- l'appareil : `ipAddress`, `deviceType`, `userAgent`.

Deux sous-onglets : « Équipe » (`space=STAFF`) et « Clients » (`space=CLIENT`). Le champ `search` accepte une adresse ou un code `USR-…`.

| Action | Route | Détail |
|---|---|---|
| Fermer une session | `DELETE /admin/security/sessions/{sessionId}?reason=` | La personne est déconnectée à son prochain appel. Réponse : la session fermée. |
| Fermer toutes les sessions d'un compte | `POST /admin/security/users/{userCode}/sessions/revoke` `{ "reason": "…" }` | Réponse `{ closedSessions }`. |
| Fermeture d'urgence | `POST /admin/security/sessions/revoke-all` `{ "scope": "STAFF"\|"CLIENT"\|"ALL", "reason": "…" }` | Ferme toutes les sessions de l'espace, **sauf celle de l'administrateur qui la demande**. Motif obligatoire (5 caractères au moins). Réponse `{ closedSessions }`. Demander une double confirmation : la personne doit saisir le mot « FERMER ». |

Pour l'historique des sessions d'un compte, y compris les sessions fermées, avec qui les a fermées et pourquoi : `GET /admin/security/users/{userCode}/sessions?activeOnly=false`.

## 4. Comptes : Équipe et Clients

**Liste** : deux onglets, `GET /sni/api/v1/admin/users?kind=STAFF` et `GET /sni/api/v1/admin/users?kind=CLIENT`. Filtres combinables : `email`, `enabled`, `locked`, `deleted`, pagination.

**Fiche d'un compte** (`GET /admin/users/{userCode}`, droit `SYSTEM:USERS`), avec ces actions :

| Action | Route | Pour | Effet |
|---|---|---|---|
| Nommer | `PUT /admin/users/{userCode}` `{ "firstname", "lastname" }` | Tous | Voir [Donner un nom](../securite/separation-equipe-clients.md#donner-un-nom-à-un-membre-de-léquipe) |
| Verrouiller | `POST /admin/security/users/{userCode}/lock` `{ "reason": "…", "minutes": 1440 }` | Tous | Compte verrouillé (`minutes` vide : jusqu'au déverrouillage) et sessions fermées. Réponse `{ closedSessions }`. |
| Déverrouiller | `POST /admin/security/users/{userCode}/unlock` `{ "reason": "…" }` | Tous | Verrou et compteur d'échecs remis à zéro. `204`. |
| Définir le mot de passe | `POST /admin/security/users/{userCode}/password` `{ "newPassword": "…", "mustChange": true }` | **Équipe seulement** | Le mot de passe est posé et les sessions sont fermées. Avec `mustChange` (vrai par défaut), la personne doit le changer à sa prochaine connexion. `204`. |
| Envoyer un lien de réinitialisation | `POST /admin/users/{userCode}/reset-password` | Tous, et seule voie pour un client | Courriel avec un lien. `202`. |
| Sessions | `GET /admin/security/users/{userCode}/sessions` | Tous | Voir 3 |
| Journal du compte | `GET /admin/audit/security-events?userCode=USR-…` | Tous | Connexions, échecs, verrouillages, changements de mot de passe |

**Règles et erreurs** :
- **Motif** : obligatoire pour verrouiller (`400` « Indiquez le motif du verrouillage »).
- **Soi-même** : on ne verrouille pas son propre compte et on ne définit pas son propre mot de passe (`403`).
- **Hiérarchie** : un administrateur n'agit pas sur un super-administrateur, et le dernier super-administrateur actif ne peut pas être verrouillé (`403`).
- **Mot de passe défini pour un client** : `400` « Ce compte n'est pas un compte de l'équipe : envoyez-lui un lien de réinitialisation ».
- **Mot de passe de l'équipe** :
  - 10 caractères au moins (paramètre `app.security.password.staff-min-length`) ;
  - une lettre et un chiffre ;
  - pas un mot de passe courant ;
  - ne reprend pas l'adresse.

  Sinon `400`, avec le message à afficher sous le champ.
- **À l'écran** : proposer un générateur de mot de passe. Afficher le mot de passe une seule fois, avec le rappel de le transmettre de vive voix ou par un canal séparé, jamais par le courriel du compte.

## 5. Codes à usage unique

Liste : `GET /admin/security/one-time-tokens?email=&used=&page=` (aussi accessible sous `/admin/one-time-tokens`). La colonne du code affiche toujours `••••••`. Sur une ligne `VALID`, le bouton « Afficher » ouvre une fenêtre qui demande le motif, puis appelle `POST /admin/security/one-time-tokens/{reference}/reveal`. Détail et règles : [affichage contrôlé](../securite/protection-des-comptes.md#affichage-contrôlé-dun-code).

## 6. Changement de mot de passe exigé

Concerne les deux frontends.

- **À la connexion** : quand la réponse porte `passwordChangeRequired: true`, ouvrir directement l'écran « Choisissez un nouveau mot de passe ».
- **Tant que le mot de passe n'est pas changé** : toute route sauf `/auth/password/change`, `/auth/me` et `/auth/logout` répond `403 PASSWORD_CHANGE_REQUIRED`. Sur ce code, renvoyer vers ce même écran.
- **Changer** : `POST /sni/api/v1/auth/password/change` `{ "currentPassword": "…", "newPassword": "…" }` renvoie `200` `{ otherSessionsClosed }`. La session en cours reste ouverte et les autres sont fermées.
- **Erreurs** :
  - `400` « Le mot de passe actuel est incorrect » ;
  - `400` « Choisissez un mot de passe différent de l'actuel » ;
  - `400` règles de mot de passe : celles de l'équipe pour un compte de l'équipe, la règle commune pour un client.
- **Ailleurs** : la même route sert au changement volontaire depuis le profil, dans les deux frontends.

## 7. Journal et alertes

- **Journal de sécurité** : `GET /sni/api/v1/admin/audit/security-events?type=&login=&userCode=&ip=&from=&to=&page=&size=`, détaillé dans [evenements-et-sessions.md](../securite/evenements-et-sessions.md). Types ajoutés le 05/12 :
  - `UNKNOWN_ACCOUNT_REQUEST`, `ACCOUNT_MAIL_THROTTLED` ;
  - `IP_BLOCKED`, `IP_BLOCK_PROPOSED`, `IP_UNBLOCKED` ;
  - `SUSPICIOUS_REQUEST`, `PUBLIC_REFERENCE_PROBE`, `CODE_REVEALED`.

  Chaque ligne avec une adresse IP renvoie à la fiche de l'adresse (`GET /admin/security/ip/addresses/{ip}`).
- **Alertes** : celles du centre d'audit. Les règles de sécurité sont `IP_BLOCKED`, `IP_SUSPECTS`, `CODE_REVEALED`, `FAILED_LOGINS` et `LOCKED_ACCOUNTS`. Les afficher en tête du module, avec le bouton « Prendre en compte » du centre d'audit.
