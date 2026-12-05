# Protection des comptes et blocage des adresses IP

> Lots S0-bis, S4a et S0-ter du plan de sécurité (05/12/2026), écrits après les tentatives de connexion du 05/12. Plan complet : `docs/backend/plan-securite/README.md`. Routes exactes : [routes.md](routes.md).

Sommaire : [Routes publiques neutres](#1-routes-publiques-neutres) · [Codes à usage unique](#2-codes-à-usage-unique) · [Comptes de l'équipe](#3-comptes-de-léquipe--pas-de-connexion-par-code) · [Nouvelle connexion](#4-courriel--nouvelle-connexion-) · [Adresse IP bloquée](#5-adresse-ip-bloquée) · [Écrans de sécurité](#6-écrans-de-sécurité-des-adresses-ip-back-office) · [Pages /verify](#7-pages-publiques-de-vérification-verify) · [Rien en clair](#8-rien-nest-lisible-en-clair) · [Paramètres](#9-paramètres)

## 1. Routes publiques neutres

Ces routes répondent **exactement de la même façon** qu'un compte existe ou non. Le frontend ne doit jamais en déduire l'existence d'un compte, et ne doit pas afficher de message du type « adresse inconnue ».

| Route | Réponse, toujours |
|---|---|
| `POST /sni/api/v1/auth/ott/request` | `200`, `{ verificationToken, message }` |
| `POST /sni/api/v1/auth/unlock-account` | `200`, `{ verificationToken, message }` |
| `POST /sni/api/v1/auth/email/verify/resend` | `200`, `{ verificationToken, message }` |
| `POST /sni/api/v1/auth/password-reset/request` | `204` sans corps |

**Détail de la réponse :**
- `message` vaut toujours « Si un compte existe pour cette adresse, un code vient d'y être envoyé. », à afficher tel quel.
- `verificationToken` est toujours présent. Il est à garder pour l'étape suivante, la saisie du code, comme avant. Pour une adresse inconnue, c'est un jeton de même forme qui ne mène à rien : la saisie du code échouera comme pour un code faux.

**Délai entre deux envois** : un même compte reçoit au plus un code par minute et un lien de réinitialisation par quart d'heure. Une demande plus proche reçoit la même réponse, mais rien n'est envoyé, et le code précédent reste valable.

À l'écran : après une demande, afficher « Consultez votre boîte de réception » avec un bouton « Renvoyer » grisé pendant 60 secondes (15 minutes pour la réinitialisation), et rien d'autre.

Avant le 05/12, ces routes répondaient `404` pour une adresse inconnue, ou renvoyaient un `verificationToken` nul.

## 2. Codes à usage unique

- **Durée de vie** : 15 minutes. Un nouveau code annule le précédent.
- **Vérification** : le code se vérifie **avec le `verificationToken` reçu à la demande**. Ce jeton désigne le compte, et le code est comparé au dernier code de ce compte.
- **Cinq essais faux invalident le code.** Il faut alors en demander un nouveau.
- **Échec** : la réponse est la même que le code soit faux, échu ou épuisé (`401`, « Invalid token »). À l'écran : « Code incorrect ou expiré », avec un lien « Recevoir un nouveau code ».

## 3. Comptes de l'équipe : pas de connexion par code

- **Refus** : un compte qui porte un rôle de l'équipe (back-office) ne peut plus se connecter avec un code reçu par courriel. `POST /auth/ott/validate` répond `401` avec le message « La connexion par code n'est pas ouverte aux comptes de l'équipe : connectez-vous avec votre mot de passe. ».
- **Pas de code envoyé** : `POST /auth/ott/request` répond comme d'habitude, mais aucun code n'est envoyé à un compte de l'équipe.
- **À l'écran du back-office** : ne pas proposer « Se connecter avec un code », seulement le mot de passe.
- **Réouverture** : paramètre `app.security.staff.code-login-enabled`.

## 4. Courriel « nouvelle connexion »

Quand un compte se connecte depuis une adresse IP qu'on ne lui connaissait pas sur les 180 derniers jours, son titulaire reçoit un courriel « Nouvelle connexion à votre compte ». Le courriel donne la date, l'adresse IP, l'appareil, la méthode (mot de passe ou code) et la marche à suivre si ce n'est pas lui. Rien n'est envoyé pour une première connexion.

Rien à faire côté frontend.

## 5. Adresse IP bloquée

Une adresse IP bloquée reçoit, sur **toutes** les routes (API, pages servies par le serveur, pages publiques), avant toute authentification :

```
HTTP 403
{ "errorCode": "ACCESS_BLOCKED", "status": 403, "message": "Accès refusé" }
```

À l'écran : sur `errorCode = ACCESS_BLOCKED`, afficher une page « Accès refusé. Si vous pensez qu'il s'agit d'une erreur, contactez-nous. », sans bouton « Réessayer ». Ne pas confondre avec un `403` ordinaire (droit manquant), qui a un autre `errorCode`.

**Blocage automatique.** Chaque événement de sécurité rapporte des points à son adresse IP, sur une fenêtre de 15 minutes :

| Signal | Points |
|---|---|
| Échec de connexion, compte inexistant | 3 |
| Échec de connexion, compte existant | 2 |
| Code faux ou jeton invalide | 5 |
| Plus de 3 comptes différents visés | 5 par compte en plus |
| Limitation de débit atteinte | 5 |
| Demande pour une adresse sans compte | 3 |
| Courriel refusé car demandé trop tôt | 3 |
| Pièce `/verify` demandée sans clé | 2 |
| Chemin de balayage (`/.env`, `/wp-admin`…) | 15 |
| Motif d'injection (SQL, script) | 20 |

**Seuil et durée** : à 30 points, l'adresse est bloquée 1 h, puis 24 h, puis 7 jours, puis jusqu'à ce qu'un administrateur la débloque (récidive comptée sur 30 jours).

**Exceptions et alerte** : une adresse de la liste blanche n'est jamais bloquée automatiquement. Chaque blocage automatique crée une alerte « Adresse IP bloquée » dans le centre d'audit.

## 6. Écrans de sécurité des adresses IP (back-office)

**Droits** : `SECURITY:READ` pour consulter, `SECURITY:MANAGE` pour bloquer, débloquer et gérer la liste blanche. Les deux sont donnés au super-administrateur et aux administrateurs. Préfixe des routes : `/sni/api/v1/admin/security/ip`.

| Écran | Route | Contenu |
|---|---|---|
| État | `GET /status` | `mode` (`OFF`, `OBSERVE`, `BLOCK`), `threshold`, `windowMinutes`, `distinctAccounts`, `durationsMinutes`, `activeBlocks`, `allowListSize`, et `yourIp`, l'adresse vue par le serveur pour cet administrateur. Afficher `yourIp` avec un bouton « Ajouter à la liste blanche » pour les bureaux. |
| Adresses suspectes | `GET /suspects?limit=50` | Tableau : `ip`, `score` sur `threshold`, `reasons` (par exemple « RATE_LIMITED +5 »), `logins` visés, `blocked`, `allowed`, `lastSeenAt`. Actions sur chaque ligne : Bloquer, Voir le détail. |
| Détail d'une adresse | `GET /addresses/{ip}` | `score`, historique `blocks` et `recentEvents` des dernières 24 h (date, type, compte, route). |
| Blocages | `GET /blocks?status=ACTIVE` (ou `ALL&page=0&size=50`) | Pour chaque blocage : `id`, `address`, `source` (`AUTO` ou `MANUAL`), `reason`, `score`, `offenseRank`, `createdAt`, `createdBy`, `expiresAt` (vide : jusqu'à levée), `hitCount` (requêtes refusées), `lastHitAt`, `active`. |
| Bloquer | `POST /blocks` `{ "address": "64.111.92.4", "minutes": 1440, "reason": "Attaque du 05/12" }` | `address` : une adresse IPv4 ou IPv6, ou une plage CIDR de `/8` à `/32` (`/128` en IPv6). `minutes` vide ou 0 : jusqu'à levée. `reason` est obligatoire. Réponse `201`. |
| Débloquer | `POST /blocks/{id}/lift` `{ "reason": "Faux positif" }` | Le blocage est levé et reste dans l'historique. |
| Liste blanche | `GET /allowlist`, `POST /allowlist` `{ "address", "label" }`, `DELETE /allowlist/{id}` | Bureaux, outils de supervision. |

**Erreurs** :
- `400` « Adresse IP ou plage invalide » ou « Plage trop large ou invalide » ;
- `400` « Indiquez le motif du blocage » ;
- `400` « Ce blocage est déjà levé » ;
- `400` « Cette adresse est déjà dans la liste blanche » ;
- `404` blocage ou entrée introuvable.

**Prudence à l'écran** : avant de bloquer une plage, ou de bloquer l'adresse `yourIp`, demander une confirmation explicite. Un administrateur peut se bloquer lui-même. Dans ce cas, le débloquage se fait depuis une autre adresse, ou en passant `app.security.ip-block.mode` à `OFF`.

Événements correspondants dans le centre d'audit (types de `security-events`) : `IP_BLOCKED`, `IP_BLOCK_PROPOSED`, `IP_UNBLOCKED`, `SUSPICIOUS_REQUEST`, `PUBLIC_REFERENCE_PROBE`, `UNKNOWN_ACCOUNT_REQUEST`, `ACCOUNT_MAIL_THROTTLED`.

## 7. Pages publiques de vérification (`/verify`)

- **Pages concernées** : factures, reçus et pièces de fonds, servies par le serveur (`/verify/doc/{n}`, `/verify/receipt/{n}`, `/verify/voucher/{n}`, `POST /verify/doc/{n}/compare`). Elles ne s'ouvrent qu'avec la clé `k` portée par le QR code imprimé.
- **Sans clé, ou avec une mauvaise clé** : la même page « Non vérifiable : scannez le QR code du document », que la pièce existe ou non. Pour `/verify/voucher`, c'est un `404` « Pièce non vérifiable ».
- **Pièces imprimées avant le 05/12** : les QR codes des reçus et des pièces de fonds ne portaient pas de clé. Ces pièces doivent être réimprimées pour être vérifiables. Les factures scellées ont toujours eu leur clé.
- **Aucun écran frontend à construire.** Si le frontend affiche un lien de vérification, il doit le reprendre tel que fourni par l'API ou par le PDF, sans le reconstruire.

## 8. Rien n'est lisible en clair

| Donnée | Avant | Depuis le 05/12 |
|---|---|---|
| Code à usage unique en base | En clair | Empreinte (HMAC) seulement |
| `GET /admin/one-time-tokens` (aussi sous `/admin/security/one-time-tokens`) | Montrait le code | `token` vaut toujours `••••••`. Chaque ligne porte `reference`. L'écran montre qui, quand et dans quel état (`VALID`, `USED`, `EXPIRED`). Voir [l'affichage contrôlé](#affichage-contrôlé-dun-code) ci-dessous. |
| Texte des courriels enregistrés (`email_delivery_log`) | En clair | Chiffré (AES-256-GCM). Le texte d'un courriel de code, de réinitialisation ou d'invitation est effacé une fois envoyé, et les anciens courriels de ce type ont été effacés. Aucune route ne renvoie le texte d'un courriel. |
| File d'envoi des courriels (RabbitMQ) | Texte en clair | Texte chiffré, déchiffré seulement au moment de l'envoi |
| Lien de réinitialisation | Empreinte seulement (inchangé) | Inchangé |

Le frontend n'a rien à adapter, sauf l'écran des codes à usage unique : la colonne « Code » affiche `••••••`, avec un bouton « Afficher » sur les lignes `VALID`.

### Affichage contrôlé d'un code

`POST /sni/api/v1/admin/security/one-time-tokens/{reference}/reveal`, corps `{ "reason": "Client au téléphone, courriel non reçu" }`.

- **Droit** : `SECURITY:REVEAL_CODE` (super-administrateur et administrateurs).
- **Motif** : obligatoire, 5 caractères au moins.
- **Réponse** : `{ reference, email, code, expiresAt }`. Afficher le code dans une fenêtre, puis l'oublier : ne pas le garder dans l'état de l'écran.
- **Code plus valable** (utilisé ou expiré) : `400` « Ce code n'est plus valable : demandez au titulaire d'en recevoir un nouveau ».
- **Traçabilité** : chaque affichage crée un événement `CODE_REVEALED` (qui, pour quel compte, motif) et une alerte « Code de connexion affiché au support » dans le centre d'audit.
- **À l'écran** : rappeler à l'agent de vérifier l'identité de la personne avant de lui lire le code.
- **Stockage** : le code est gardé chiffré, jamais en clair. La vérification se fait toujours par son empreinte.

## 9. Paramètres

Domaine `SECURITY` (`GET/PUT /sni/api/v1/admin/settings`) :

| Clé | Défaut | Effet |
|---|---|---|
| `app.security.ip-block.mode` | `BLOCK` | `OFF` : rien n'est compté ni bloqué, blocages manuels compris. `OBSERVE` : le score est calculé et les blocages sont seulement proposés, avec une alerte. `BLOCK` : blocage automatique. |
| `app.security.ip-block.threshold` | `30` | Score de blocage |
| `app.security.ip-block.window-minutes` | `15` | Fenêtre du score |
| `app.security.ip-block.distinct-accounts` | `3` | Comptes visés avant les points `DISTINCT_ACCOUNT` |
| `app.security.ip-block.durations-minutes` | `60,1440,10080,0` | Durée selon la récidive (0 : jusqu'à levée) |
| `app.security.ip-block.weights` | vide | Poids remplaçant ceux par défaut : `CLÉ=points,…` |
| `app.security.ip-block.scan-paths` | liste | Chemins de balayage |
| `app.security.client-ip.cloudflare` | `false` | Adresse réelle lue dans `CF-Connecting-IP`, si la requête vient de Cloudflare |
| `app.security.one-time-token.cooldown-seconds` | `60` | Délai entre deux codes envoyés à un même compte |
| `app.security.password-reset.cooldown-seconds` | `900` | Délai entre deux liens de réinitialisation envoyés à un même compte |
| `app.security.staff.code-login-enabled` | `false` | Connexion par code pour l'équipe |
| `app.security.new-login-alert.enabled`, `...days` | `true`, `180` | Courriel « nouvelle connexion » |
| `app.security.data-encryption.key` | vide | Clé de chiffrement (32 octets en base64, à poser dans l'environnement). Vide : dérivée du secret de hachage des jetons. |

Alertes du centre d'audit (domaine `AUDIT`) :
- `bokati.audit.alerts.ip-blocked` (1) : une adresse IP bloquée automatiquement dans l'heure suffit ;
- `bokati.audit.alerts.ip-suspects` (1) : en mode observation, une adresse IP au-dessus du seuil dans l'heure suffit.
