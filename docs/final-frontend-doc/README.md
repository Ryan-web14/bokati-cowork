# Documentation frontend de référence

Tout ce qu'un frontend doit savoir pour appeler l'API de Bokati Cowork : chaque route, qui peut l'appeler, ce qu'elle attend, ce qu'elle renvoie, et comment les modules fonctionnent.

Cette documentation est écrite pour être lue par un humain **et** par un agent (un autre Claude) qui code le frontend. Elle remplace, pour le frontend, les anciens fichiers de `docs/frontend/` : en cas de désaccord, c'est celle-ci qui suit le code.

## Comment s'en servir

| Je cherche | Je lis |
| --- | --- |
| Les règles communes à toutes les routes (connexion, erreurs, pagination, identifiants, dates) | ce fichier, en entier, avant tout le reste |
| La liste des modules et leur taille | [MODULES.md](MODULES.md) |
| À quoi sert un module, ses statuts, ses parcours, ce qu'il faut côté écran | `<module>/README.md` |
| Toutes les routes d'un module, en une table | `<module>/routes.md` |
| Une route précise : accès, paramètres, corps, réponse, et chaque champ JSON | `<module>/routes/<Contrôleur>.md` |
| Les mêmes informations pour un programme (génération de types, client API) | `<module>/routes.json` |

Méthode conseillée pour un agent : lire ce fichier, puis le `README.md` du module visé, puis seulement le fichier `routes/<Contrôleur>.md` des routes utilisées. Chaque fichier `routes/<Contrôleur>.md` se suffit à lui-même : il contient, en fin de fichier, tous les modèles JSON qu'il cite.

## Ce qui est généré et ce qui est rédigé

- **Généré depuis le code** : `MODULES.md`, `<module>/routes.md`, `<module>/routes/*.md`, `<module>/routes.json`. Chemins, verbes, droits exigés, paramètres et champs JSON y sont exacts au moment de la génération. Ne pas les modifier à la main : voir [Régénérer](#régénérer).
- **Rédigé** : ce fichier et les `<module>/README.md`, écrits en lisant les contrôleurs et les services.

Les modules suivent les paquets du code : `features/<module>` pour les modules métier, `securite` pour `security/` (connexion, comptes, rôles), `parametres` pour `core/settings`, `socle` pour le reste de `core/` (audit, adresses, pays, devises, maintenance, file d'événements, courriels). Quatre dossiers rédigés regroupent des écrans dont les routes sont générées ailleurs : `modeles` (modèles de documents et de courriels), `audit` (centre d'audit, routes dans `socle`), `listes-de-choix` (valeurs fixes, listes de l'administrateur, recherches de choix, routes dans `socle`) et **`centre-securite`** (le module unique de la sécurité : tableau de bord, adresses IP, sessions, comptes de l'équipe et des clients, codes, journal ; routes dans `securite` et `socle`) : voir [centre-securite](centre-securite/README.md). **Tout champ à valeurs connues du serveur se remplit par une liste déroulante alimentée par le serveur** : voir [listes-de-choix](listes-de-choix/README.md).

## Adresse de l'API

- Toutes les routes de l'API commencent par `/sni/api/v1`. Quelques pages publiques n'ont pas ce préfixe (`/verify/**`, `/public/**`).
- En développement : `http://localhost:8080`. La description OpenAPI est sur `/v3/api-docs` (avec un jeton) et l'interface Swagger sur `/swagger-ui.html`. Toutes deux sont désactivées en production.
- Les origines autorisées (CORS) sont configurées côté serveur (`CORS_ALLOWED_ORIGINS`). Un nouveau domaine de frontend doit y être ajouté.

## Connexion et jetons

1. Portail client : `POST /sni/api/v1/auth/login` avec `{ "email": "...", "password": "..." }`. Back-office : `POST /sni/api/v1/auth/admin/login`, seul jeton accepté par l'administration (depuis le 05/12/2026, [séparation](securite/separation-equipe-clients.md)). La réponse contient `accessToken`, `refreshToken`, `emailVerified` et `roles` (la liste des rôles **et** des droits du compte). Détails : [securite/README.md](securite/README.md).
2. Chaque appel porte l'en-tête `Authorization: Bearer <accessToken>`. En production, le jeton d'accès vit 15 minutes et le jeton de rafraîchissement 7 jours. En développement, le jeton d'accès vit 7 jours par défaut (`APP_JWT_ACCESS_EXPIRATION_MS`) : tester le rafraîchissement avec une durée courte avant de livrer.
3. Sur une réponse `401`, appeler `POST /sni/api/v1/auth/refresh` avec `{ "refreshToken": "..." }`, remplacer les jetons, puis rejouer l'appel une fois. Si le rafraîchissement échoue, renvoyer vers l'écran de connexion.
4. `POST /sni/api/v1/auth/logout` met fin à la session. `GET /sni/api/v1/auth/me` renvoie le compte connecté et ses droits.

Le serveur ne garde pas de session : tout passe par le jeton.

## Qui peut appeler quoi

Chaque route indique son accès sous l'une de ces formes :

| Accès | Règle |
| --- | --- |
| `public, sans jeton` | Aucune authentification. La route a souvent son propre contrôle : jeton de partage, signature, rappel d'un opérateur de paiement. |
| `tout compte connecté` | N'importe quel jeton valide. |
| `membre connecté au portail` | Chemins `/sni/api/v1/client/**` et `/sni/api/v1/portal/kyc/**`. Le compte doit avoir `ROLE_MEMBER`, être rattaché à un membre non supprimé, et ce membre doit avoir l'accès portail activé. Sinon : `403`. |
| `back-office : rôle d'administration et droit X` | Tout le reste de `/sni/api/v1/**`. Le compte doit avoir un rôle d'administration (liste dans [MODULES.md](MODULES.md)) **et** le droit `X`. Le droit s'écrit indifféremment `MODULE:ACTION` ou `MODULE_ACTION`. `ROLE_SUPER_ADMIN` passe cette règle sans condition. |
| `contrôle supplémentaire sur la méthode` | Une règle `@PreAuthorize` s'ajoute à la précédente. Elle s'applique à tout le monde, `ROLE_SUPER_ADMIN` compris : il doit porter le droit cité. |

Pour afficher ou masquer un bouton, comparer le droit exigé par la route à la liste `roles` reçue à la connexion (ou renvoyée par `/auth/me`). Le serveur reste juge : un refus renvoie `403`, avec le droit manquant dans `requiredPermission` quand la règle d'URL est en cause.

## Format des réponses

**Identifiant de requête.** Chaque réponse porte l'en-tête `X-Request-Id`. L'afficher avec les messages d'erreur (« Référence : ... ») : il retrouve la requête dans les journaux et le journal d'audit. Le frontend peut envoyer son propre `X-Request-Id` (8 à 64 caractères : lettres, chiffres, `.`, `_`, `-`) ; sinon le serveur en crée un. L'en-tête est lisible depuis le navigateur (CORS expose tous les en-têtes de l'API).

- **Pas d'enveloppe.** Une route renvoie directement l'objet décrit dans sa ligne « Réponse » : un objet, une liste, ou une page. Le type `ApiResponse<T>` existe dans le code mais aucune route ne l'utilise.
- **Page maison** `PaginatedResponse<T>` (123 routes) :

```json
{
  "data": [ { } ],
  "pageable": {
    "page": 0, "size": 20, "totalPages": 3, "totalElements": 47,
    "first": true, "last": false, "hasNext": true, "hasPrevious": false,
    "sort": { }
  }
}
```

- **Page Spring** `Page<T>` (17 routes) : objet de pagination de Spring Data, dont les éléments sont dans `content`. Sa forme exacte dépend de la configuration de Spring Data : la relever une fois sur une vraie réponse avant de l'exploiter.
- **Fichiers** : une réponse « fichier (octets) » renvoie le contenu brut (PDF, image, CSV…). Le nom proposé est dans l'en-tête `Content-Disposition`.
- **Vide** : « vide » signifie un corps vide, en général avec le statut `204` ou `200`.

## Paramètres de pagination

Les routes paginées acceptent `page` (à partir de `0`), `size` et `sort=champ,ASC|DESC` (répétable). La taille et le tri par défaut de chaque route sont indiqués dans sa table de paramètres.

## Identifiants : codes en texte

Depuis le 17/11/2026, les identifiants techniques ne partent plus en nombres JSON (un navigateur arrondissait ceux qui dépassent `2^53`, par exemple `7319298661696688123` devenu `7319298661696688000`, d'où des `404`). Le nom du champ ne change pas, seule sa valeur passe en texte :

- Tout champ `id`, ou dont le nom finit par `Id` ou `Ids` (`accountId`, `lineIds`…), vaut un **code identifiant** : un préfixe lisible du type, un tiret, puis 13 caractères, par exemple `"id": "VR-6B4TZB9ZPRKZV"` pour une déclaration de TVA. Marqué « code identifiant (texte) » dans les modèles.
- Tout autre entier 64 bits trop grand pour un navigateur (`createdBy` d'un compte, par exemple) arrive aussi en code. Les petits entiers (compteurs, tailles, montants entiers) restent des nombres : marqués « entier int64 (texte au-delà de 2^53) ».

Règles pour le frontend :

1. Garder le code tel quel, **en texte**, et le renvoyer tel quel : dans un chemin (`/accounting/vat-returns/VR-6B4TZB9ZPRKZV/detail`), un paramètre de requête ou un corps JSON (`"accountId": "ACC-6B4TZB9ZPRKZV"`).
2. Le serveur accepte aussi l'ancien nombre (en texte ou en nombre JSON), sans perte s'il est envoyé en texte : les liens déjà enregistrés restent valides.
3. Ne jamais convertir un identifiant en nombre (`Number(id)`, `parseInt(id)`, `+id`) : un code donne `NaN`, et le serveur répond `400` « Valeur « NaN » invalide pour le paramètre id (code identifiant attendu…) ». Typer les identifiants en `string` côté frontend.
4. Le préfixe n'est qu'une aide à la lecture : comparer deux identifiants par la chaîne entière, ne pas en déduire le type.
5. Les codes métier (`ticketNumber`, `walletNumber`, `documentNumber`, codes de contrat…) ne changent pas ; ils restent préférables quand une route en propose.

## Dates et heures

- Un champ « date-heure ISO 8601 UTC » (`Instant`) arrive en UTC, par exemple `2026-11-08T10:15:30.123Z`. **Dans un corps JSON envoyé au serveur**, il doit porter son fuseau (`Z` ou `+01:00`), sinon la requête est refusée en `400`.
- Dans un **paramètre de requête**, une date-heure sans fuseau est acceptée et lue dans le fuseau de l'application (`app.time-zone`).
- Un champ « date-heure locale sans fuseau » (`LocalDateTime`, par exemple les plages de réservation) s'écrit `2026-11-08T10:15:00`, sans `Z` ni décalage : c'est l'heure du lieu, à afficher telle quelle.
- Un champ « date AAAA-MM-JJ » (`LocalDate`) est une date sans heure, par exemple `2026-11-08`.
- Dans un **paramètre de requête** de type date (`from`, `to`…), envoyer de préférence `2026-11-28`. Depuis le 04/12/2026, un instant ISO est aussi accepté : il est ramené à la date du fuseau de l'application. Ainsi, `2026-11-27T23:00:00.000Z` donne le 28/11 et `2026-12-04T22:59:59.999Z` le 04/12. Avant, ces valeurs étaient refusées en `400 TYPE_MISMATCH`.
- Une heure seule (`LocalTime`, horaires d'ouverture) s'écrit `HH:mm` ou `HH:mm:ss`.

## Corps des requêtes

- **JSON strict.** Une propriété inconnue est refusée en `400` (`VALIDATION_FAILED`), et le message la nomme avec la liste des propriétés attendues. N'envoyer que les champs du modèle : pas de champ d'affichage, pas d'objet complet renvoyé tel quel.
- Une énumération vide (`""`) est refusée en `400` : omettre le champ ou envoyer `null`.
- **Fichiers** : les routes marquées `multipart/form-data` reçoivent leurs fichiers en parties de formulaire, avec un nom indiqué dans la table des paramètres. Taille maximale : **10 Mo** par fichier et par requête.

## Idempotence

Les routes qui créent un mouvement sensible (paiement, stock, portefeuille…) acceptent l'en-tête `Idempotency-Key`, indiqué sur la route (« conseillé » ou « obligatoire »). Le frontend génère une clé unique (UUID) **par intention de l'utilisateur**, la garde pendant les nouvelles tentatives du même envoi, et en crée une nouvelle pour une nouvelle action. Une même clé rejouée renvoie la première réponse au lieu de refaire l'opération. Une route « conseillé » peut devenir obligatoire par configuration du serveur (`IDEMPOTENCY_REQUIRED_OPERATIONS`) : l'envoyer toujours.

## Erreurs

Les erreurs métier et de validation ont toutes la même forme :

```json
{
  "errorCode": "VALIDATION_FAILED",
  "status": 400,
  "message": "Invalid request parameters.",
  "traceId": "3f0c...",
  "errors": ["email : must not be blank"]
}
```

- `message` : la phrase à afficher (souvent en français pour les règles métier).
- `errors` : le détail champ par champ, quand il existe.
- `traceId` : à afficher ou à journaliser, il permet de retrouver l'erreur dans les journaux du serveur.
- En développement seulement : `path`, `debugMessage`, `exceptionName`.

Codes d'erreur (`errorCode`) : `BAD_REQUEST`, `VALIDATION_FAILED`, `CONSTRAINT_VIOLATION`, `TYPE_MISMATCH`, `MISSING_PARAMETER`, `RESOURCE_NOT_FOUND`, `RESOURCE_ALREADY_EXISTS`, `CONFLICT`, `OPERATION_NOT_ALLOWED`, `UNAUTHORIZED`, `FORBIDDEN`, `ACCESS_DENIED`, `INSUFFICIENT_PRIVILEGES`, `INVALID_CREDENTIALS`, `BAD_CREDENTIALS`, `INVALID_TOKEN`, `TOKEN_EXPIRED`, `ACCOUNT_LOCKED`, `FILE_STORAGE_ERROR`, `FILE_SIZE_EXCEEDED`, `INVALID_FILE_FORMAT`, `UNSUPPORTED_MEDIA_TYPE`, `MEDIA_TYPE_NOT_SUPPORTED`, `METHOD_NOT_SUPPORTED`, `ENDPOINT_NOT_FOUND`, `SERVICE_UNAVAILABLE`, `INTERNAL_SERVER_ERROR`.

Réponses dédiées (lot KG6, 17/11/2026) :

| Cas | Statut | `errorCode` | Message |
| --- | --- | --- | --- |
| Fichier ou envoi trop volumineux | `413` | `FILE_SIZE_EXCEEDED` | « Fichier ou envoi trop volumineux (maximum 10 Mo). » |
| Paramètre d'URL ou de chemin invalide (nombre, date, énumération) | `400` | `TYPE_MISMATCH` | « Valeur « X » invalide pour le paramètre space · valeurs admises : … » ; `errors[]` nomme le paramètre |
| Valeur invalide dans le corps (énumération, format) | `400` | `VALIDATION_FAILED` | « Valeur « X » invalide pour lines.[0].unit · valeurs admises : … » |
| Paramètre obligatoire absent | `400` | `MISSING_PARAMETER` | « Paramètre obligatoire manquant : X. » |
| Transaction annulée (données changées entre-temps, verrou, étape en échec) | `409` | `CONFLICT` | « L'opération n'a pas pu aboutir … Rechargez puis réessayez. » |

Avant, ces cas tombaient en `500`. Le corps absent ou illisible répond « Corps de la requête absent ou illisible. ». Les messages du KYC et de la GED sont en français.

Les refus de la couche de sécurité ont une autre forme :

```json
{ "status": 401, "error": "Unauthorized", "message": "Authentication is required to access this resource.", "path": "/sni/api/v1/..." }
{ "status": 403, "error": "Forbidden", "message": "You do not have permission to access this resource.", "path": "/sni/api/v1/...", "requiredPermission": "BILLING:READ" }
```

Un trop grand nombre d'appels renvoie `429` avec `{ "errorCode": "TOO_MANY_REQUESTS", "status": 429, "message": "Too many requests. Please try again later." }` : attendre avant de réessayer.

## Temps réel

Un canal WebSocket STOMP est ouvert sur `/ws` (avec SockJS). La trame `CONNECT` doit porter l'en-tête `Authorization: Bearer <accessToken>`. Abonnements sur `/topic/...` et `/user/queue/...`, envois sur `/app/...`. Les sujets `/topic/admin/`, `/topic/inventory/` et `/topic/support/` sont réservés au back-office. Les sujets publiés sont décrits dans les README des modules qui les utilisent (`notification`, `support`, `inventory`).

Jeton expiré : si le jeton d'accès a expiré (15 minutes), le serveur refuse le `CONNECT` par une trame `ERROR` dont l'en-tête `message` vaut `TOKEN_EXPIRED`, puis ferme la connexion. Le navigateur doit alors rafraîchir son jeton (`POST /sni/api/v1/auth/refresh`, comme pour un 401 de l'API) et se reconnecter avec le nouveau. Pour éviter ce refus, relire le jeton courant à chaque (re)connexion, dans `beforeConnect` du client STOMP, au lieu de garder celui de la première connexion. Tout autre refus porte un autre message (`WebSocket authentication failed`, `Session revoked`...) : renvoyer alors vers la connexion.

## Régénérer

Après un changement de routes ou de DTO, relancer la génération décrite dans [tools/frontend-doc/README.md](../../tools/frontend-doc/README.md). Les README rédigés ne sont pas touchés : les relire si le fonctionnement a changé.
