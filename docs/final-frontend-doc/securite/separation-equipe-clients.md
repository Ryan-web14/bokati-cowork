# Séparation de l'équipe et des clients

> Depuis le 05/12/2026. Plan : `docs/backend/plan-securite/README.md`. Le Centre de sécurité est décrit dans [../centre-securite/README.md](../centre-securite/README.md).

## Deux connexions, deux espaces

| Espace | Route de connexion | Pour qui | Le jeton ouvre |
|---|---|---|---|
| `STAFF` (back-office) | `POST /sni/api/v1/auth/admin/login` `{ email, password }`, ou `POST /auth/login` avec `space: "BACK_OFFICE"` (l'ancienne façon, toujours acceptée) | Comptes de l'équipe seulement. Un compte sans rôle d'équipe reçoit `403` « Ce compte n'a pas accès à l'espace d'administration ». | L'API d'administration (`/sni/api/v1/...` hors `/client`) et les sujets WebSocket de l'équipe |
| `CLIENT` (portail) | `POST /sni/api/v1/auth/login` sans `space`, ou connexion par code (`/auth/ott/validate`) | Tout le monde, y compris un membre de l'équipe qui est aussi client | Le portail (`/sni/api/v1/client/**`, `/portal/kyc`) |

- **Espace dans la réponse** : la réponse de connexion porte `space` (`STAFF` ou `CLIENT`). Le jeton d'accès le porte aussi.
- **Rafraîchissement** : `/auth/refresh` garde l'espace de la session. Un jeton client ne devient jamais un jeton d'équipe.
- **Aucun jeton client côté administration**, super-administrateur compris : l'API d'administration répond `403` à un jeton `CLIENT`.
- **Aucun jeton d'équipe sur le portail** : le portail répond `403` à un jeton `STAFF`.
- **Connexion par code** : réservée aux clients. Elle est fermée aux comptes de l'équipe ([détail](protection-des-comptes.md#3-comptes-de-léquipe--pas-de-connexion-par-code)).

## À faire dans les frontends

1. **Back-office** : se connecter par `POST /auth/admin/login` (ou garder `space: "BACK_OFFICE"`). Retirer « Se connecter avec un code ».
2. **Après le déploiement**, les sessions du back-office ouvertes avant le 05/12 sont des sessions `CLIENT` : leurs appels à l'administration reçoivent `403`. Sur un `403` juste après la mise à jour, renvoyer vers l'écran de connexion du back-office.
3. **Portail** : rien ne change (`/auth/login` sans `space`).
4. Pour une personne qui est à la fois dans l'équipe et cliente : deux connexions distinctes, une par frontend.

Paramètre de secours : `app.security.staff.require-staff-token` (`true`). Le passer à `false` rouvre temporairement l'administration aux jetons `CLIENT`, le temps de mettre à jour le frontend.

## Comptes de l'équipe et comptes clients, listés à part

`GET /sni/api/v1/admin/users?kind=STAFF` liste les comptes de l'équipe, c'est-à-dire ceux qui portent un rôle du back-office :
- `SUPER_ADMIN`, `ADMIN`, `MANAGER`, `FINANCE`, `CASHIER` ;
- `STAFF`, `SUPPORT`, `KYC_REVIEWER`, `AUDITOR`, `VIEWER`, `OPERATIONS_AGENT`.

`GET /sni/api/v1/admin/users?kind=CLIENT` liste les autres comptes. Sans `kind`, la route rend tous les comptes, comme avant. Les filtres `email`, `enabled`, `locked`, `deleted` et la pagination se combinent avec `kind`.

Dans le Centre de sécurité, deux onglets distincts : « Équipe » (`kind=STAFF`) et « Clients » (`kind=CLIENT`). Les actions sensibles (mot de passe défini par un administrateur, sessions, verrouillage) sont décrites dans le [Centre de sécurité](../centre-securite/README.md).

## Donner un nom à un membre de l'équipe

Un compte de l'équipe créé sans nom apparaît sous sa seule adresse dans les listes et l'audit. Pour le nommer :

`PUT /sni/api/v1/admin/users/{userCode}` (droit `SYSTEM:USERS`), corps partiel :

```json
{ "firstname": "Sara", "lastname": "PEMBET" }
```

- Seuls les champs envoyés sont modifiés : `firstname`, `lastname`, et aussi `email`, `isAccountEnabled`, `isAccountLocked`, `roleNames`.
- `userCode` est le code `USR-…` du compte, celui de la liste.
- Le nom apparaît ensuite dans les listes, les courriels (« Bonjour Sara ») et la fiche collaborateur ([fiche-collaborateur.md](fiche-collaborateur.md) : fonction, signature, supérieur N+1).
- À la création (`POST /sni/api/v1/admin/users`), `firstname` et `lastname` sont à renseigner directement.
