Auteur : Codex | Date : 2026-12-09 | Action : Documenter la rotation et la révocation des refresh tokens

# Sessions de renouvellement

## Contrat

- À la connexion, le backend crée une famille de session propre à l’appareil et émet un refresh JWT signé avec un identifiant unique (`jti`) et l’identifiant de cette famille.
- Seul le refresh courant est actif. Le backend consomme son identifiant par une mise à jour conditionnelle atomique, puis émet et persiste un nouvel identifiant dans la même famille.
- La présentation d’un identifiant déjà consommé signale un rejeu : le backend révoque tous les refresh tokens de la famille avant de refuser l’appel. La transaction conserve cette révocation malgré la réponse d’authentification refusée.
- La déconnexion révoque la famille portée par le cookie présenté, puis efface les cookies. Les sessions ouvertes sur d’autres appareils, dont les familles sont différentes, restent indépendantes.
- Les identifiants, familles, utilisateurs, expirations et dates de consommation/révocation sont conservés dans `refresh_token_sessions`. Le JWT brut n’est jamais persisté.
- Un nettoyage planifié supprime les sessions révoquées ou expirées ; la rétention suit donc la validité des JWT et les besoins de détection de rejeu.

## Compatibilité et exploitation

Les refresh tokens historiques sans `jti`/`family_id` ne peuvent pas être associés de façon fiable à une session et sont refusés. Les utilisateurs concernés devront se reconnecter au prochain renouvellement. L’expiration côté JWT et cookie reste pilotée par `app.jwt.refresh-expiration` (7 jours par défaut).

La révocation porte sur les refresh tokens. Les access tokens déjà émis restent utilisables jusqu’à leur expiration (6 heures par défaut) ; leur révocation immédiate demanderait un mécanisme distinct de liste de révocation côté filtre d’authentification.

La table est ajoutée via le mécanisme courant `spring.jpa.hibernate.ddl-auto=update` des profils dev/prod. Avant un déploiement avec `ddl-auto` désactivé, créer une migration additive équivalente et vérifier la mise à jour du schéma. Le nettoyage planifié s’exécute chaque jour à 03:00 (cron `app.security.refresh-session-cleanup-cron`).
