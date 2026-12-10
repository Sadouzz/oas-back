Auteur : Codex | Date : 2026-12-10 | Action : Documenter l’isolation et la résolution centrale du garage

# Isolation des données par garage

## Résolution partagée du contexte

`GarageContextPolicy` est la source commune pour interpréter le périmètre du filtre ORM et valider l’identifiant sélectionné. `GarageContextResolver` charge le garage autorisé pour les opérations métier : garage du compte Agent/Technicien, garage positif explicitement choisi par le SUPER_AGENT, ou garage explicitement choisi par un Client pour réserver un rendez-vous. Un contexte absent, un garage inconnu ou un garage demandé qui ne correspond pas au contexte du personnel est refusé. Aucun flux métier ne choisit un garage global par ordre de base.

## Résolution du périmètre HTTP

- Un agent autre que `SUPER_AGENT` est limité au garage de son compte. La valeur `X-Garage-ID` ne peut pas remplacer son garage.
- Un `SUPER_AGENT` doit sélectionner un garage pour consulter les données portant le filtre Hibernate `garageFilter`. Sans sélection, le filtre reçoit un identifiant impossible et ne retourne aucune donnée de garage. Un en-tête absent ne signifie donc plus « tous les garages ».
- Un identifiant `X-Garage-ID` non numérique, nul ou négatif est refusé en HTTP 400.
- Un technicien est limité à son garage. Les comptes Agent/Technicien sans garage ne récupèrent aucune donnée correspondant au filtre.
- Une erreur lors de l’activation du filtre interrompt la requête ; elle n’est pas avalée.

La liste des garages nécessaire au choix du SUPER_AGENT reste disponible via le contrôleur dédié, dont l’entité `Garage` n’utilise pas `garageFilter`.

## Affectation lors de la création

Pour les entités `TenantAware` dont le garage doit être affecté automatiquement, l’agent ou le technicien connecté doit disposer d’un garage. Le SUPER_AGENT doit transmettre un `X-Garage-ID` positif. Les contextes manquants sont refusés ; un identifiant mal formé produit HTTP 400.

## Limites et contrôles associés

Le filtre Hibernate est une protection de périmètre pour les requêtes ORM annotées ; il ne remplace pas les contrôles de propriété et d’autorisation dans les services. Les profils Client et les routes publiques ne sont pas filtrés par ce mécanisme : leurs contrôleurs/services doivent restreindre les données à leur propriétaire ou à leur usage public. Depuis la correction OAS-012, `/api/fournisseurs/**` est réservé aux rôles et droits métier autorisés ; les pages publiques du site ne consultent plus ce répertoire interne.

Les lectures directes par identifiant, les requêtes SQL natives et les chemins d’écriture doivent être vérifiés dans leurs services consommateurs avant d’élargir cette règle à d’autres endpoints.
