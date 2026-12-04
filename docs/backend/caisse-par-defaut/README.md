# Caisse par défaut et ouverture par un administrateur (23/11/2026)

Branche `feature/revue-comptable` (passe entre K1 et K2). Migrations : dev `V402__caisse_par_defaut_et_ouverture_administrateur.sql`, prod `V396__caisse_par_defaut_et_ouverture_administrateur.sql` (contenu identique).

## Demandes

1. Une session ouverte par un administrateur ou un super-administrateur ne demande pas de validation.
2. Un administrateur confirme une session de caisse, qu'il en soit le caissier ou non.
3. Le système crée une caisse par défaut qui accepte les paiements par défaut. Elle est close chaque mois, et ses sessions aussi.
4. La comptabilité suit la caisse automatiquement. Le système livre les écritures, montre les comptes où il écrit et permet de les modifier ; l'expert peut intervenir au passage des écritures.

## Ce qui change

| Sujet | Avant | Après |
|---|---|---|
| Ouverture par un administrateur | Affectation à la caisse, poste autorisé, motif hors horaires exigés ; un écart d'ouverture mettait la session en `OPENING`, à confirmer avec un motif | `ADMIN` ou `SUPER_ADMIN` : rien de tout cela. La session est `OPEN` tout de suite. Hors horaires, elle est notée « Ouverture hors horaires par un administrateur ». Un écart d'ouverture part quand même en revue et le responsable est prévenu. Trace : `openingChecksWaivedBy`. La caisse doit rester active, et un coffre n'a toujours pas de session |
| Confirmer une ouverture | Le caissier de la session seulement | Le caissier, ou n'importe quel administrateur. Le motif d'écart reste demandé |
| Paiement sans session | Espèces refusées (« La session de caisse est obligatoire ») ; chèque, virement et mobile money hors plateforme rattachés à aucune session | Tout va à la session ouverte de la caisse par défaut `CSR-DEFAULT`. Les espèces entrent dans son solde ; les autres moyens sont rattachés à la session sans entrer dans le compte des espèces |
| Caisse par défaut | n'existait pas | Créée au démarrage (`DefaultCashRegisterInitializer`), ou au premier paiement sans session. Type `MAIN`, tous moyens, `systemManaged = false` (un administrateur peut y compter, sortir des espèces, remettre en banque), politique de fin de mois `CARRY_OVER`. Sa session est tenue par `SYSTEM` |
| Fin de mois de la caisse par défaut | sans objet | Le worker de fin de mois clôt sa session au montant attendu, sans comptage, et en rouvre une avec ce solde comme fonds ; le rapport de clôture part à l'administration, à la gérance et au responsable. En fin de passage, le worker s'assure qu'elle a une session ouverte |

## Fermer une caisse sans comptage à zéro (03/12/2026)

Demande : « La fermeture d'une caisse ne nécessite pas que son comptage soit à zéro ; si aucune caisse principale n'est définie, le système en crée une par défaut qui reversera les fonds dedans. »

| Avant | Après |
|---|---|
| `PATCH /cash-registers/{code}/close` refusé tant que le dernier comptage ne valait pas zéro (ou si la caisse n'avait jamais été comptée) | Fermeture possible. Les fonds restants sont reversés par un transfert `REMITTANCE` en transit vers la caisse principale |
| Un coffre (session technique permanente) ne pouvait pas être fermé | Sa session technique n'empêche plus la fermeture ; son solde est reversé de la même façon |

- **Caisse principale, dans l'ordre** :
  1. la caisse mère ;
  2. sinon la caisse `MAIN` du même site ;
  3. sinon la caisse par défaut `CSR-DEFAULT`, créée par le système si elle manque.

  Elle devient la caisse mère de la caisse fermée, et le changement est historisé.
- **Session de fermeture** : ouverte au nom de l'administrateur, elle porte le fonds (`OPENING_FLOAT`) et la sortie (`TRANSFER_OUT`, compte de transit). Elle se clôt à zéro, avec un motif qui nomme la caisse principale et le transfert. Le dernier comptage de la caisse passe à 0.
- **Réception** : la caisse principale compte et confirme la réception (`PATCH /cash-registers/transfers/{n}/receive`), par une autre personne que celle qui a fermé la caisse. Pour la caisse par défaut, l'envoi d'un transfert (remise en banque par exemple) passe par sa session système ; la réception est automatique (section suivante).
- **Fermeture par un administrateur** : le transfert est reçu aussitôt (section suivante).
- **La caisse par défaut ne se ferme pas** : elle reçoit les paiements sans session et les fonds des caisses fermées.

Tests (`CashRegisterAdminServiceImplTest`) :
- fonds reversés à la caisse principale du site ;
- sans caisse principale, la caisse par défaut reçoit ;
- caisse sans fonds fermée sans transfert ;
- caisse par défaut non fermable.

## Réception automatique et administrateur (04/12/2026)

**Caisse par défaut** : tout transfert vers `CSR-DEFAULT` (fonds d'une caisse fermée, remise d'une caisse fille) est reçu aussitôt :
- pour le montant envoyé, sans comptage ni second intervenant ;
- dans sa session système, avec `receivedBy = SYSTEM` ;
- l'ordre passe directement en `RECEIVED`, avec un `TRANSFER_IN` de même montant.

**Administrateur** (`ROLE_ADMIN`, `ROLE_SUPER_ADMIN`), tout passe sans second intervenant :

| Opération | Avant | Après |
|---|---|---|
| Transfert envoyé (dont les fonds d'une caisse fermée) | En transit, compté par une autre personne | Reçu aussitôt pour le montant envoyé, dans la session ouverte de la caisse destinataire (session technique pour un coffre), `receivedBy` = l'administrateur. Sans session ouverte, il reste en transit. |
| Réception de son propre transfert | Refusée | Acceptée |
| Opération au-delà d'un seuil ou d'un plafond, ajustement | `PENDING`, second visa d'une autre personne | `CONFIRMED` aussitôt, l'administrateur en est le viseur (`approvedBy`) ; `requiresSignature` et `riskScore` restent renseignés |
| Visa d'une opération qu'il a saisie, ou de sa session | Refusé | Accepté |
| Décision sur l'écart d'une session qu'il a tenue | Refusée | Acceptée |
| Décision sur sa propre demande de caisse | Refusée | Acceptée |

Le responsable de la caisse destinataire reçoit un courriel « Transfert de caisse reçu automatiquement ». La trace reste complète : qui a envoyé, qui a reçu, quand.

Tests (`CashOperationsServiceImplTest`) :
- transfert d'un administrateur reçu aussitôt ;
- sans session ouverte, il reste en transit ;
- un administrateur reçoit son propre transfert ;
- transfert vers la caisse par défaut reçu par `SYSTEM` ;
- un administrateur vise sa propre opération.

## Comptabilité de la caisse

C'était déjà en place, et la caisse par défaut en profite sans réglage :
- **Suivi automatique** : chaque mouvement de caisse et chaque paiement devient une pièce comptable, par le moteur d'imputation.
- **Compte et journal de la caisse** : le serveur crée pour chaque caisse son compte `571x` et son journal `CA-571x`, au premier mouvement. La caisse par défaut reçoit les siens de la même façon.
- **Comptes visibles** : chaque pièce livrée montre ses comptes, et le schéma qui l'a produite se consulte et se corrige (mode expert du moteur d'imputation).
- **Modification** : depuis K1, Reclasser, Corriger ou Recomptabiliser, avec la trace des lignes produites par le système.
- **Intervention de l'expert** :
  - un journal passé en `autoValidate = false` livre ses pièces en brouillard, que l'expert relit avant validation ;
  - au-delà du seuil, la seconde validation s'applique.

Le choix de l'imputation au moment de la saisie (mode expert à la saisie) vient en K7.

## Pour l'exploitant

- Rien à configurer : la caisse est créée au premier démarrage après déploiement.
- Pour remettre en banque les espèces de la caisse par défaut : sortie ou transfert depuis sa session, par un administrateur.
- La caisse par défaut ne peut pas recevoir de session humaine : sa session `SYSTEM` est toujours ouverte. Les caissiers gardent leurs propres caisses.
- La renommer ou changer son responsable se fait comme pour une autre caisse. La désactiver fait refuser les paiements sans session.

## Tests

- `CashDefaultRegisterTest` :
  - création de la caisse et de sa session `SYSTEM` ;
  - reprise de la session ouverte ;
  - refus quand la session est suspendue ;
  - report de fin de mois ;
  - ouverture sans validation par un super-administrateur ;
  - contrôles gardés pour un caissier.
- `CashRegisterAccessGuardTest` : un administrateur ouvre sans affectation, depuis un poste non autorisé et hors horaires.
- `CashSessionLifecycleServiceImplTest` :
  - un administrateur confirme l'ouverture d'une session qui n'est pas la sienne, un autre utilisateur non ;
  - l'écart d'une ouverture par un administrateur part en revue.
- `PaymentGapsFixTest` : un paiement en espèces sans session va à la caisse par défaut.
- `CashCorrectionsC0Test` : son utilisateur de test est désormais un caissier. Il était administrateur, ce qui aurait levé les contrôles que ce test vérifie.
