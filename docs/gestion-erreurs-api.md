Auteur : Codex | Date : 2026-12-10 | Action : Documenter les réponses d’erreur publiques et leur corrélation

# Gestion des erreurs API

## Contrat public

Les erreurs imprévues renvoient un `ErrorResponse` avec statut HTTP, titre, message générique, chemin et identifiant de corrélation. Les erreurs attendues de domaine (ressource absente, conflit explicite, requête invalide ou accès refusé) gardent un message utilisateur contrôlé. Les messages d’exceptions techniques, traces, détails SQL et chemins locaux ne sont pas renvoyés au client.

Les réponses d’erreur construites localement par les contrôleurs conservent le format existant (notamment la clé `message`) pour limiter les changements côté Angular; leur message passe par `ApiErrorMessages`.

## Exploitation

Pour les exceptions non prévues et violations d’intégrité, le backend journalise la cause côté serveur avec l’identifiant de requête du conteneur. La même valeur apparaît dans `correlationId` lorsque l’erreur est construite par le gestionnaire global. Elle permet de rapprocher un signalement utilisateur du journal sans communiquer la cause technique dans la réponse.

## Limites de périmètre

Les contrôleurs qui renvoient déjà des réponses métier explicites ne sont pas modifiés. Les logs techniques restent accessibles uniquement dans l’environnement serveur; les règles de rétention et d’accès aux logs relèvent de l’exploitation.
