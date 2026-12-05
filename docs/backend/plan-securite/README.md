# Plan de sécurisation des comptes (équipe et clients)

Établi le 05/12/2026, après des tentatives de connexion et une demande de réinitialisation de mot de passe relevées dans le centre d'audit. Rien n'est encore codé : ce document fixe l'état des lieux, les lots et les décisions à prendre.

## 1. Ce que montre le centre d'audit (05/12, vers midi)

| Heure | Adresse IP | Événement | Lecture |
|---|---|---|---|
| 12:11:02 | 196.206.162.43 | `LOGIN_FAILURE` probe-nonexistent2@elleaose.com | Adresse inventée : on teste si le serveur distingue un compte inconnu |
| 12:11:43 | 178.226.143.182 | `LOGIN_FAILURE` admin@snc-cg.com | Cible le super-administrateur, avec une coquille sur le domaine (snc au lieu de sni) |
| 12:11:59, 12:12:02 | 64.111.92.4 | `LOGIN_FAILURE` probe-nonexistent3@elleaose.com (2 fois) | Même test d'énumération |
| 12:12:10 | 64.111.92.4 | `LOGIN_FAILURE` contact@elleaose.com | Adresse de contact publique de l'exploitant |
| 12:12:28 | 64.111.92.4 | `PASSWORD_RESET_REQUESTED` admin@kerservice.com, courriel envoyé | Le compte existe : la route l'a confirmé (voir l'écart 4) |
| 12:14:12 | 64.111.92.4 | `RATE_LIMITED` POST `/auth/password-reset/form` | Tentatives sur le formulaire de réinitialisation, freinées |
| 12:16:34, 12:16:36 | 64.111.92.4 | `LOGIN_FAILURE` admin@snc-cg.com, probe-nonexistent@elleaose.com | Suite des essais |
| 12:17:31 | 64.111.92.4 | `RATE_LIMITED` GET `/auth/password-reset/form` | Limitation active |

**Lecture d'ensemble.**
- **Une démarche méthodique** : des adresses nommées « probe-nonexistent » pour tester l'énumération des comptes, puis les comptes d'administration, l'adresse de contact, et la réinitialisation d'un compte réel.
- **Trois adresses IP** : 64.111.92.4 est la principale, et deux autres apparaissent une fois.
- **Ça peut être un test de pénétration commandé** (le vocabulaire « probe » le suggère) ou un attaquant : à vérifier avec l'équipe.
- **Ce qui a tenu** :
  - aucune connexion réussie ;
  - la limitation de débit a freiné le formulaire de réinitialisation ;
  - le courriel de réinitialisation est parti au vrai titulaire, et le lien ne sert qu'à lui.
- **Ce qui a fui** : le serveur a confirmé que admin@kerservice.com existe.

**Suite, de 12:25 à 12:38** (même adresse IP 64.111.92.4) :
- **Deux nouvelles réinitialisations** demandées pour admin@kerservice.com, à 12:27 et à 12:38. Le titulaire reçoit un courriel à chaque fois : c'est du harcèlement par courriel, et un essai pour qu'il clique par erreur. Aucune limite par compte n'empêche ces envois répétés.
- **Énumération des pièces publiques**, freinée par la limitation de débit : `/verify/doc/INV-2026-000042`, `INV-CUS-20260422-00000001`, `INV-COM-20260830-00000001`, et `/verify/voucher/DDF-202611-000001`. Les numéros sont séquentiels et se devinent.
  - **Facture** : sans la clé du QR code, la page ne montre que le numéro, le type, la date et l'état. C'est voulu, mais elle confirme quand même que la facture existe.
  - **Pièce de fonds** (`/verify/voucher`) : **aucune clé**. Le montant, la date, le nombre d'impressions et, pour une pièce annulée, **le nom de la personne qui l'a annulée** sont lisibles par n'importe qui. C'est une fuite.
- **Nouvel essai de compte inexistant** : zz-nonexistent-probe-9f2a@elleaose.com.
- **`ACCESS_DENIED` de divine.ekouliki@elleaose.com** (102.129.92.180) sur `/billing/dunning/notices/documents/...` : ce n'est pas l'attaque. C'est un membre de l'équipe à qui il manque un droit sur les relances.

**Lot S0-bis : correctif urgent, avant les décisions.**
1. **Réinitialisation et code de connexion** : réponse neutre pour toute adresse (écart 4), et au plus un courriel par compte toutes les 15 minutes, paramétrable. Au-delà, la demande est ignorée en silence et un événement est tracé.
2. **`/verify/voucher`** : sans la clé du QR code, seuls le numéro, le type et l'état « valide » ou « annulée » sont montrés. Plus de montant ni de nom.
3. **`/verify/doc` et `/verify/receipt`** : une même réponse « introuvable ou non vérifiable » sans la clé, pour qu'on ne puisse plus confirmer l'existence d'un numéro. Le QR code porte toujours la clé, il continue donc de fonctionner.

**À faire tout de suite, sans code (lot S0) :**
1. **Vérifier si c'est un test commandé.** Si ce n'est pas le cas, bloquer 64.111.92.4 (et les deux autres adresses) dans Cloudflare.
2. **Prévenir le titulaire de admin@kerservice.com** : la demande de réinitialisation ne vient pas de lui, il ne doit pas cliquer, et il doit changer son mot de passe s'il l'utilise ailleurs.
3. **Changer les mots de passe des comptes d'administration** (admin@sni-cg.com et les comptes de l'équipe) pour des mots de passe longs et uniques, puis fermer leurs sessions.
4. **Dans Cloudflare** : activer la protection contre les robots, et ajouter une règle de limitation sur `/sni/api/v1/auth/*`.

## 2. État des 16 écarts relevés

| # | Écart | État au 05/12 |
|---|---|---|
| 1 | Code à usage unique faux ou échu : 500 | **Réglé** le 08/11 |
| 2 | Verrouillage après 5 échecs annulé par la transaction | **Réglé** le 16/11 (lot A2) |
| 3 | Messages des 403 métier remplacés par « Access to this resource is forbidden. », ceux des identifiants invalides par « Invalid credentials provided. » | **Ouvert** (`GlobalExceptionHandler.java:80` et `:119`) |
| 4 | Routes publiques qui révèlent si une adresse existe | **Ouvert**, et c'est ce qui a servi le 05/12 : `ott/request` et `password-reset/request` répondent 404 pour une adresse inconnue (`AuthenticationServiceImpl.ottLogin`, `resetPassword`). `unlock-account` et `email/verify/resend` ont un message neutre, mais `verificationToken` est nul pour une adresse inconnue et rempli sinon, ce qui trahit aussi l'existence du compte. |
| 5 | Connexion par code qui ignore le verrou et la désactivation | **Réglé** (`assertAccountUsable`) |
| 6 | Un compte désactivé reçoit « compte verrouillé » | **Ouvert** (`UserServiceImpl.deactivateUser` pose aussi le verrou) |
| 7 | `GET /admin/users?deleted=true` ne renvoie rien | **Ouvert** (`@SQLRestriction` sur `Users`) |
| 8 | `PUT /admin/users/{code}` avec `isAccountEnabled=false` ne ferme pas les sessions | **Ouvert** |
| 9 | `POST /admin/provisioning/staff` perd le mot de passe généré ; mot de passe exigé même s'il est généré | **Ouvert** |
| 10 | Modifier un droit sans changer son nom échoue ; erreurs de validation en 500 ; `action` ignorée | **Ouvert** |
| 11 | Modification d'un rôle fragile : NullPointerException, pas de réactivation, nom en majuscules, 500 et 400 au lieu de 404 | **Ouvert** |
| 12 | Supprimer un rôle ou un droit utilisé : 500 probable | **Ouvert**, non vérifié à l'exécution |
| 13 | `RoleResponse.permissions` toujours nul | **Ouvert** |
| 14 | Règles de mot de passe différentes selon la route | **Ouvert**. Il existe une règle commune (`PasswordPolicyValidator` : 6 caractères, une lettre, un chiffre, une liste de mots de passe courants), mais seuls la réinitialisation et l'invitation du super-administrateur l'appliquent. L'inscription et le changement au portail demandent 8 caractères sans autre règle. La réinitialisation par un administrateur et la création par `POST /admin/users` n'ont aucune règle. |
| 15 | Codes à six chiffres non uniques entre comptes (`findByToken` attend une seule ligne) | **Ouvert** |
| 16 | Messages en anglais sur les routes publiques et les rôles | **Ouvert** |

**Bilan** : 3 écarts réglés, 13 ouverts. Les plus graves pour l'attaque observée sont le 4 (énumération), le 14 (mots de passe faibles possibles) et le 15 (code unique global).

**Ce qui est déjà en place**, à garder :
- **Limitation de débit** par route et par adresse IP : 5 connexions par minute, 3 codes par 10 minutes, inscription, envoi de fichiers.
- **Verrouillage** après 5 échecs, pour 30 minutes.
- **Courriels et domaines** : refus des domaines jetables, vérification MX.
- **Détails techniques des erreurs** (`debugMessage`, `exceptionName`) : réservés au développement, cachés en production.
- **En-têtes de sécurité HTTP** : HSTS, interdiction de l'affichage en cadre.
- **Événements de sécurité** visibles dans le centre d'audit.

Il n'existe **aucune double authentification**.

## 3. Lots proposés

Chaque lot se livre sur une branche, avec ses tests et sa doc, et marque « Réglé » les écarts qu'il corrige.

### S1 · Ne plus rien révéler (écarts 3, 4, 16)
- **Réponse identique pour toute adresse**, connue ou non, sur les quatre routes publiques : `ott/request`, `password-reset/request`, `unlock-account`, `email/verify/resend`. Même message, même code (200), un `verificationToken` toujours présent (factice pour une adresse inconnue), et un temps de réponse comparable.
- **Connexion** : même erreur et même durée pour un compte inconnu et pour un mauvais mot de passe. Pour un compte inconnu, le serveur fait quand même un calcul de hachage factice.
- **Messages** : en français sur toutes les routes publiques. Le message français d'une `ForbiddenException` métier est rendu tel quel ; les refus de Spring Security restent génériques.

### S2 · Mots de passe (écarts 9, 14)
- **Une seule règle partout** : inscription, changement au portail, réinitialisation, création et réinitialisation par un administrateur, invitation.
  - Longueur minimale paramétrable : par exemple 10 caractères pour l'équipe et 8 pour les clients.
  - Lettres et chiffres.
  - Refus de l'adresse e-mail ou du nom dans le mot de passe.
  - Liste étendue des mots de passe les plus courants, embarquée dans l'application, sans appel extérieur.
- **Historique** : pas de réutilisation des N derniers mots de passe.
- **Compte créé par un administrateur** : plus de mot de passe transmis en clair. Le compte reçoit un lien de création de mot de passe, comme l'invitation du super-administrateur, et le premier changement est obligatoire.
- **Tout changement de mot de passe ferme les autres sessions.**

### S3 · Double authentification (nouveau)
- **Méthode principale** : code TOTP (application d'authentification : Google Authenticator, Microsoft Authenticator…).
- **Secours** : 10 codes à usage unique, et un code par courriel si l'exploitant l'autorise.
- **Obligatoire pour l'équipe** : super-administrateur, administrateurs, finance, caisse ; la liste des rôles est un paramètre. **Facultative pour les clients**, avec une option pour l'imposer à un client entreprise.
- **Appareil de confiance** : 30 jours, paramétrable.
- **Mise en place guidée** : QR code, confirmation par un premier code, puis codes de secours.
- **Réinitialisation** par un super-administrateur, tracée et notifiée.
- **Revalidation des actions sensibles** (dans les 10 dernières minutes) : rôles et droits, paramètres de sécurité, exports de données, remboursements et virements au-delà d'un seuil, suppression de comptes.

### S4 · Détecter et réagir (nouveau)
- **Freinage progressif par compte** : délai croissant après chaque échec, en plus du verrou.
- **Freinage par adresse IP, tous comptes confondus**, contre le « credential stuffing » : au-delà de N échecs sur des comptes différents, l'adresse IP est bloquée temporairement (durée paramétrable), avec un événement `IP_BLOCKED`.
- **Alertes au super-administrateur** (courriel, et WhatsApp si un modèle est approuvé) :
  - rafale d'échecs ;
  - adresse IP bloquée ;
  - connexion d'un compte de l'équipe depuis un nouvel appareil ou un nouveau pays ;
  - réinitialisation demandée pour un compte de l'équipe ;
  - compte de l'équipe verrouillé.
- **Courriel « nouvelle connexion »** à tout utilisateur qui se connecte depuis un appareil inconnu, avec un lien « ce n'était pas moi ». Ce lien ferme toutes les sessions et verrouille le compte jusqu'à une réinitialisation.
- **Courriel de réinitialisation** : il précise l'adresse IP et l'heure de la demande, et dit « si vous n'êtes pas à l'origine de cette demande, ignorez ce message ».
- **Défi anti-robot** (Cloudflare Turnstile) après 3 échecs, sur la connexion, la réinitialisation et l'inscription. C'est un service extérieur : décision D4.
- **Tableau de bord sécurité** dans le centre d'audit : échecs par adresse IP et par compte, adresses bloquées (avec débloquage manuel), comptes verrouillés.

### S4a · Détection d'attaque et blocage des adresses IP dans l'application (demande du 05/12)

**Score par adresse IP.** Chaque événement de sécurité déjà tracé rapporte des points à son adresse IP, sur une fenêtre glissante de 15 minutes. Les poids sont paramétrables ; valeurs proposées :

| Signal | Points |
|---|---|
| Échec de connexion sur un compte inexistant | 3 |
| Échec de connexion sur un compte existant | 2 |
| Plusieurs comptes visés depuis la même adresse IP | +5 par compte au-delà de 3 |
| Limitation de débit atteinte (`RATE_LIMITED`) | 5 |
| Demande de réinitialisation ou de code pour un compte (au-delà de 2) | 3 |
| Pièce publique introuvable (`/verify` sans clé, énumération) | 2 |
| Code ou jeton invalide, jeton JWT falsifié | 5 |
| Chemins de balayage (`/.env`, `/wp-admin`, `/actuator`, `.git`…) | 15 |
| Motif d'injection dans une requête (SQL, script) | 20 |

**Blocage automatique.**
- **Seuil** : un score de 30 en 15 minutes bloque l'adresse IP.
- **Durée croissante en cas de récidive** : 1 h, puis 24 h, puis 7 jours, puis jusqu'à levée manuelle.
- **Réponse à une adresse IP bloquée** : 403 « Accès refusé », sans détail, sur toute l'application (portail, back-office, pages publiques), avant toute authentification.
- **Traçabilité** : chaque refus incrémente un compteur et un événement `IP_BLOCKED_HIT` (agrégé, pour ne pas inonder l'audit).

**Liste noire et liste blanche.**
- **Liste noire** (`security_ip_block`) : adresse IP ou plage (CIDR), motif, origine (`AUTO`, `MANUAL`), date de fin (vide = permanent), auteur, nombre de refus, dernier refus, levée (qui, quand).
- **Liste blanche** (`security_ip_allow`) : bureaux, supervision, partenaires. Une adresse IP de la liste blanche n'est jamais bloquée automatiquement, mais ses événements restent tracés.
- **Routes du back-office**, droit `SECURITY:MANAGE` : lister les blocages, bloquer à la main (adresse IP ou plage, durée, motif), lever un blocage, gérer la liste blanche, voir le score et les événements d'une adresse IP.
- **Centre d'audit** : chaque blocage automatique crée une alerte au super-administrateur (courriel), avec les événements qui l'ont causé.

**Comptes attaqués depuis plusieurs adresses IP** (attaque distribuée) : on ne bloque pas les adresses IP une à une. Le compte passe en protection renforcée : défi anti-robot (D4) ou freinage, et alerte au super-administrateur.

**Prérequis indispensable : la vraie adresse IP du client.** L'application est derrière Cloudflare puis le routeur Heroku. L'adresse IP doit être lue dans `CF-Connecting-IP`, en ne faisant confiance qu'aux requêtes qui passent par Cloudflare. Sinon, le blocage toucherait les serveurs de Cloudflare, donc tous les utilisateurs. Le paramètre `app.security.client-ip.header` est vérifié au démarrage et visible dans le tableau de bord sécurité.

**Facultatif (D5)** : blocage par pays, via l'en-tête `CF-IPCountry`.

**Paramètres** (`app.security.ip-block.*`) : activation, seuil, fenêtre, poids, durées de récidive, liste des chemins de balayage, mode « observation » (le score est calculé et les blocages seulement proposés, pour régler les seuils avant de bloquer vraiment).

### S5 · Sessions (écart 8)
- **Liste des sessions actives**, pour l'utilisateur (« mes appareils ») et pour l'administrateur : appareil, adresse IP, date. Fermeture d'une session ou de toutes.
- **Fermeture automatique de toutes les sessions** à la désactivation, au verrouillage, au changement de mot de passe, au changement de rôles et à la réinitialisation de la double authentification.
- **Équipe** : durée maximale de session plus courte (par exemple 12 h d'inactivité et 7 jours au plus) ; clients inchangés. Paramètres.
- **Jeton de rafraîchissement** lié à l'appareil qui l'a reçu ; une réutilisation suspecte ferme toute la famille de jetons (le délai de grâce actuel est gardé).

### S6 · Administration des comptes, rôles et droits (écarts 6, 7, 10, 11, 12, 13)
- **Désactivé et verrouillé deviennent deux états distincts**, avec des messages distincts.
- **Comptes supprimés** consultables par `deleted=true`.
- **Droits** : modification sans renommage, `action` prise en compte, erreurs en 400 avec message, 404 quand introuvable.
- **Rôles** : modification sûre (champs absents ignorés, réactivation possible, libellé tel que saisi), 404 quand introuvable, `permissions` renseigné dans la réponse.
- **Suppression d'un rôle ou d'un droit encore utilisé** : refusée avec la liste de ses utilisateurs, ou retrait des liens après confirmation.
- **Restriction facultative du back-office** à une liste d'adresses IP ou de pays (paramètre, vide par défaut).

### S7 · Codes et jetons (écart 15)
- **Un code à six chiffres se vérifie avec son jeton de vérification**, et non plus seul. Les codes ne se mélangent plus entre comptes.
- **5 essais au plus par code**, puis le code est invalidé.
- **Codes et jetons de réinitialisation** : stockés hachés, à usage unique, invalidés à l'émission d'un nouveau.
- **Rotation documentée des secrets** (JWT, hachage des jetons) sans déconnecter tout le monde : deux clés valides pendant la transition.

### S8 · Configuration et contrôle
- **CORS** : en production, `app.security.cors.allowed-origins` ne doit lister que les domaines du frontend (valeur par défaut `*`).
- **Proxys de confiance** : vérifier `app.security.rate-limit.trusted-proxy-count` avec Cloudflare devant Heroku, pour que la limitation se fasse sur l'adresse IP réelle du client.
- **Analyse des dépendances vulnérables** (OWASP dependency-check) dans la construction.
- **Liste de contrôle de test d'intrusion** rejouée à la fin : énumération, force brute, réinitialisation, codes, sessions, élévation de droits, accès entre clients. Des tests automatisés couvrent chaque point.

## 4. Ordre proposé

1. **S0** tout de suite, côté exploitant.
2. **S1 et S7** : ils ferment ce qui a servi le 05/12 (énumération, codes).
3. **S4a** (détection et blocage des adresses IP), puis **S4** (alertes, défi anti-robot).
4. **S2, puis S3** : mots de passe, puis double authentification de l'équipe.
5. **S5, puis S6** : sessions, puis administration des comptes, rôles et droits.
6. **S8** : configuration et contrôle final.

## 5. Décisions à prendre

| # | Question | Proposition |
|---|---|---|
| D1 | Double authentification obligatoire pour quels rôles ? | Toute l'équipe (rôles du back-office) ; facultative pour les clients |
| D2 | Code par courriel accepté comme second facteur de secours ? | Oui pour les clients ; non pour le super-administrateur (application et codes de secours seulement) |
| D3 | Longueur minimale des mots de passe | 10 pour l'équipe, 8 pour les clients |
| D4 | Défi anti-robot Cloudflare Turnstile (service extérieur, sans donnée client) ? | Oui, après 3 échecs |
| D5 | Restriction du back-office par adresse IP ou par pays ? | Paramètre prévu, vide par défaut |
| D6 | Durée des sessions de l'équipe | 12 h d'inactivité, 7 jours au plus |
| D7 | Alertes par WhatsApp en plus du courriel ? | Courriel d'abord ; WhatsApp une fois le modèle approuvé |
