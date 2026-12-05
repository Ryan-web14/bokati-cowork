# OneTimeTokenAdminController

> Fichier généré par `tools/frontend-doc` depuis le code. Ne pas le modifier à la main : relancer la génération.

Module [securite](../README.md) · 4 route(s).

## Routes

<a id="r-get-sni-api-v1-admin-one-time-tokens"></a>
### GET /sni/api/v1/admin/one-time-tokens

- Accès : back-office : rôle d'administration et droit `SYSTEM:SETTINGS` ; contrôle supplémentaire sur la méthode : `hasRole('ADMIN') or hasRole('SUPER_ADMIN')`
- Réponse : `PaginatedResponse<OneTimeTokenAdminController.OneTimeTokenView>`
- Modèles : [PaginatedResponse](#m-PaginatedResponse), [OneTimeTokenAdminController.OneTimeTokenView](#m-OneTimeTokenAdminController-OneTimeTokenView)
- Code : `src/main/java/com/sni/bokaticowork/security/authentication/controller/OneTimeTokenAdminController.java`, méthode `list`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `email` | requête | `String` |  |  |
| `used` | requête | `Boolean` |  |  |
| `page, size, sort` | requête (pagination) | `Pageable` |  | size=20 |

<a id="r-post-sni-api-v1-admin-one-time-tokens-reference-reveal"></a>
### POST /sni/api/v1/admin/one-time-tokens/{reference}/reveal

- Accès : back-office : rôle d'administration et droit `SYSTEM:SETTINGS` ; contrôle supplémentaire sur la méthode : `hasAuthority('SECURITY:REVEAL_CODE')`
- Corps JSON (facultatif) : `OneTimeTokenAdminController.RevealRequest`
- Réponse : `OneTimeTokenAdminController.RevealedCode`
- Modèles : [OneTimeTokenAdminController.RevealedCode](#m-OneTimeTokenAdminController-RevealedCode), [OneTimeTokenAdminController.RevealRequest](#m-OneTimeTokenAdminController-RevealRequest)
- Code : `src/main/java/com/sni/bokaticowork/security/authentication/controller/OneTimeTokenAdminController.java`, méthode `reveal`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `reference` | chemin | `Long` (code identifiant ou nombre) | oui |  |

<a id="r-get-sni-api-v1-admin-security-one-time-tokens"></a>
### GET /sni/api/v1/admin/security/one-time-tokens

- Accès : back-office : rôle d'administration et droit `SECURITY:READ` ; contrôle supplémentaire sur la méthode : `hasRole('ADMIN') or hasRole('SUPER_ADMIN')`
- Réponse : `PaginatedResponse<OneTimeTokenAdminController.OneTimeTokenView>`
- Modèles : [PaginatedResponse](#m-PaginatedResponse), [OneTimeTokenAdminController.OneTimeTokenView](#m-OneTimeTokenAdminController-OneTimeTokenView)
- Code : `src/main/java/com/sni/bokaticowork/security/authentication/controller/OneTimeTokenAdminController.java`, méthode `list`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `email` | requête | `String` |  |  |
| `used` | requête | `Boolean` |  |  |
| `page, size, sort` | requête (pagination) | `Pageable` |  | size=20 |

<a id="r-post-sni-api-v1-admin-security-one-time-tokens-reference-reveal"></a>
### POST /sni/api/v1/admin/security/one-time-tokens/{reference}/reveal

- Accès : back-office : rôle d'administration et droit `SECURITY:MANAGE` ; contrôle supplémentaire sur la méthode : `hasAuthority('SECURITY:REVEAL_CODE')`
- Corps JSON (facultatif) : `OneTimeTokenAdminController.RevealRequest`
- Réponse : `OneTimeTokenAdminController.RevealedCode`
- Modèles : [OneTimeTokenAdminController.RevealedCode](#m-OneTimeTokenAdminController-RevealedCode), [OneTimeTokenAdminController.RevealRequest](#m-OneTimeTokenAdminController-RevealRequest)
- Code : `src/main/java/com/sni/bokaticowork/security/authentication/controller/OneTimeTokenAdminController.java`, méthode `reveal`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `reference` | chemin | `Long` (code identifiant ou nombre) | oui |  |

## Modèles

Les champs JSON de chaque type cité plus haut, et des types qu'ils contiennent.

<a id="m-OneTimeTokenAdminController-OneTimeTokenView"></a>
#### OneTimeTokenAdminController.OneTimeTokenView

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `reference` | entier int64 (texte au-delà de 2^53) |  |  |
| `token` | texte |  |  |
| `email` | texte |  |  |
| `userId` | texte |  |  |
| `firstname` | texte |  |  |
| `lastname` | texte |  |  |
| `createdAt` | date-heure ISO 8601 UTC |  |  |
| `expiredAt` | date-heure ISO 8601 UTC |  |  |
| `used` | booléen |  |  |
| `expired` | booléen |  |  |
| `status` | texte |  |  |

<a id="m-OneTimeTokenAdminController-RevealedCode"></a>
#### OneTimeTokenAdminController.RevealedCode

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `reference` | entier int64 (texte au-delà de 2^53) |  |  |
| `email` | texte |  |  |
| `code` | texte |  |  |
| `expiresAt` | date-heure ISO 8601 UTC |  |  |

<a id="m-OneTimeTokenAdminController-RevealRequest"></a>
#### OneTimeTokenAdminController.RevealRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `reason` | texte |  |  |
