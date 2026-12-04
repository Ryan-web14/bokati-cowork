# Moteur de prix des ressources : prix manquant et superposition (23/11/2026)

Branche `hotfix/moteur-prix-ressources`, partie de `new-main`. Aucune migration.

## Constat

Signalement : « le moteur de prix ne fonctionne toujours pas, l'utilisation intelligente des règles prix n'est pas prise en compte, et les superpositions puis l'utilisation ne passent pas ».

J'ai relu les règles de la base de développement (lecture seule). Sur la salle `RES-SAL-202606-00000000` :

| Règle | Unité | Rôle | Conditions |
|---|---|---|---|
| 2 | HOUR | prix de base 15000, priorité 10 | lundi, 8 h-18 h |
| 9 | DAY | prix de base 105014 | aucune |
| 12 | HOUR | +20 % (avec un prix 35000 saisi, que le formulaire imposait) | samedi, 11 h-23 h |

Le tarif horaire général (21000) avait été supprimé. Défauts trouvés :

1. **Calcul à l'heure abandonné** dès qu'une tranche n'avait pas de prix horaire de base (samedi, lundi après 18 h). Résultat : la journée entière facturée (105014 pour deux heures), ou refus si l'heure était imposée. La majoration du samedi ne s'appliquait jamais.
2. **Réservation gratuite** quand aucune unité n'avait de prix pour le créneau (salle `RES-SAL-202609-00000001` hors du lundi 8 h-18 h ; prix réservés aux membres pour un client public).
3. **Ajustements exclusifs** : un seul ajustement non cumulable s'appliquait, toutes natures confondues. Une majoration du samedi et une remise membre s'excluaient, la priorité choisissait. Entre deux remises de même priorité, la plus récente l'emportait, pas la meilleure pour le client.
4. **Saisie** :
   - le prix était obligatoire pour un ajustement, alors qu'il n'y sert à rien ;
   - une plage horaire qui passe minuit était refusée, alors que le moteur sait la calculer.
5. **Suggestions de créneaux** calculées sans le client, donc sans ses prix.

## Correctifs

- **`ResourcePriceEngine`** :
  - **prix manquant** : déduit d'une unité voisine au prorata ; à défaut, prix de référence de l'unité (sa règle de base la plus générale qui vise ce client) ; puis les ajustements de l'unité s'appliquent. La ligne du devis et la trace de la réservation disent d'où vient le prix ;
  - **plus de gratuit par erreur** : refus `400` quand la ressource a des prix, mais aucun pour ce client ;
  - **superposition** : prix fixe, puis majorations, puis remises. La remise non cumulable retenue est la plus prioritaire puis la plus avantageuse ;
  - une unité sans aucune règle n'est jamais inventée, même imposée.
- **`ResourcePricingRuleServiceImpl`** :
  - prix facultatif et ignoré pour un ajustement (enregistré nul) ;
  - valeur obligatoire pour un ajustement ;
  - plage qui passe minuit admise, plage vide refusée.
- **`BookingSuggestionServiceImpl`** : prix au contexte du client ; un créneau sans prix est proposé sans montant au lieu de faire tomber la liste.

Doc frontend : [tarifs.md](../../final-frontend-doc/ressource/fonctions/tarifs.md), section « Prix manquant et superposition des règles ».

## Tests

- `ResourcePriceEngineTest` :
  - la salle relevée :
    - samedi 12 h-14 h : 25203,36, à l'heure, déduit de la journée et majoré ;
    - heure imposée le samedi : calculée ;
    - lundi 17 h-19 h : 25501,40 ;
  - majoration et remise membre superposées ;
  - meilleure remise pour le client ;
  - prix de référence ;
  - refus au lieu de gratuit ;
  - ressource sans prix gratuite.
- Ajustés :
  - `ResourceR7Test` : le cas incohérent est une plage vide, plus une plage qui passe minuit ;
  - `SlotSuggestionsAndOccupancyTest` : le calcul reçoit le contexte.
- Non-régression : tests unitaires des ressources, réservations, facturation, abonnements et clients (1 157).

## À noter pour l'exploitant

- La règle 12 garde en base son prix 35000, sans effet. Il disparaît à la prochaine modification de la règle.
- Si le samedi doit avoir son propre prix horaire, il faut créer un prix de base HOUR le samedi. La majoration de +20 % s'appliquera alors sur ce prix au lieu du prix déduit de la journée.
- Les réservations déjà enregistrées gardent leur prix ; une modification de créneau les recalcule avec le nouveau moteur.

## Détail du prix dans la vérification de disponibilité (04/12/2026)

`POST /bookings/check-availability` renvoie maintenant `priceDetail` :
- les tranches du moteur (`PriceResult.lines`) ;
- les unités comparées ;
- `explanation`, des phrases en français produites par `PriceExplanation`.

On voit ainsi quelle règle a donné le prix, ou qu'il a été déduit d'une autre unité.

Exemple relevé le 04/12 sur la salle de réunion : vendredi de 15 h à 18 h, aucun prix horaire ne couvre le créneau, car le « Tarif heures ouvrables » ne vaut que le lundi. Le moteur déduit l'heure de la journée : 105 014 / 10 h = 10 501,4 XAF de l'heure.

Tests : `PriceExplanationTest`.

## Règle permanente, découpage des forfaits et combinaison (04/12/2026)

Demande de l'exploitant : cumuler, sur une même réservation, la règle valable en permanence et les règles spéciales qui ne valent qu'à certains jours ou certaines heures.

| Avant | Après |
|---|---|
| Hors créneau, la journée ramenée à l'heure (10 501,4) passait avant le prix horaire de l'unité | Le prix de référence de l'unité passe d'abord. La déduction d'une autre unité ne sert plus que pour une unité sans prix de base. |
| Un forfait était tarifé au prix de son heure de début | Un forfait est découpé aux bornes des règles : chaque tranche paie sa part, au prix et aux ajustements de son créneau |
| Une seule unité par réservation | Recherche, jour par jour, de la suite d'heures et de forfaits la moins chère ; elle est comparée à chaque unité seule, à la semaine et au mois |

- **Code** : `ResourcePriceEngine` :
  - `combine` : jour par jour, coupé à minuit ;
  - `best` : recherche mémorisée par instant ; à coût égal, le moins de morceaux ;
  - `hours` et `forfait` : les morceaux ;
  - `bounds` : prend désormais les bornes horaires des règles à l'heure, à la demi-journée et à la journée.
- **Sur plusieurs jours** : une journée couvre le jour entier, et une demi-journée sa moitié, comme avant.
- **Unité imposée** : un seul forfait, découpé.
- **`PriceResult.Line`** gagne `unit`. Dans `Alternative`, `unit = null` désigne la combinaison. Une combinaison est rendue en `HOUR`, avec les heures totales et un prix moyen.
- **Tests** :
  - `ResourcePriceEngineTest` : règle permanente, mélange lundi et samedi, combinaison heures et journée, journée découpée, unité avec seulement des ajustements ;
  - `PriceExplanationTest` : combinaison expliquée ;
  - `BookingPricingCalculatorTest` : 6 h et 5 h 30 en demi-journée plus des heures.

### Paramètres et facture par morceau (04/12/2026)

- **Paramètres** (`platform-settings.tsv`, domaine `RESOURCES`) :
  - `combine-units` (`true`) ;
  - `slice-forfaits` (`true`) ;
  - `missing-price-order` (`UNIT_REFERENCE_FIRST` ou `DERIVED_FIRST`) ;
  - `forfait-start-step-minutes` (`60`) : un forfait peut commencer à chaque pas, pas seulement aux bornes des règles ;
  - `invoice-detail` (`SEGMENTS` ou `SINGLE`).
- **Exemple de pas** : le lundi de 8 h à 20 h, la facturation retenue est 2 h × 15 000, puis une journée de 10 h à 20 h, soit 135 014.
- **Facture** :
  - `BookingBillableBridge` écrit `billable_item.invoice_lines_json` (migration V403 dev / V397 prod) à partir de la trace du prix (`BookingInvoiceSegments`) ;
  - `BillingDocumentServiceImpl.createInvoiceFromBillableItems` en fait une ligne par morceau, si la somme égale le montant de l'élément, sinon une seule ligne ;
  - il n'y a qu'une seule ligne pour un prix ajusté par l'équipe, une couverture partielle ou un seul morceau.
- **Tests** : `BookingInvoiceSegmentsTest`, et `ResourcePriceEngineTest` (pas, paramètres).

### Choix de l'unité et durée des forfaits (04/12/2026)

- **`app.resources.pricing.unit-choice`** :
  - `CHEAPEST`, par défaut, reprend le comportement existant ;
  - `DURATION` facture dans l'unité de la durée (`intended`) : à l'heure sous une journée, sauf une demi-journée exacte, et en journée au-delà. La combinaison est permise à partir d'une journée si elle est moins chère.
- **Prix de référence** : il respecte désormais `minDurationMinutes` et `maxDurationMinutes`, si bien qu'une journée réservée à 8 h et plus ne sert plus pour 7 h.
- **Tests** : `ResourcePriceEngineTest`, avec `aMinimumDurationKeepsTheDayForLongBookings` et `theUnitCanFollowTheDuration`.
