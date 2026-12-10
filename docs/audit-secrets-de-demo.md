Auteur : Codex | Date : 2026-12-10 | Action : Supprimer les mots de passe de démonstration codés en dur

# Mots de passe de démonstration et utilitaires locaux

## Changements

- `DemoDataSeeder` reste limité au profil `dev` et à `app.seed.enabled=true`. Son mot de passe est maintenant fourni par `DEMO_DATA_PASSWORD` (`app.seed.demo-password`) ; le seeder refuse de démarrer si la valeur n'est pas renseignée ou ne respecte pas la politique courante (15 caractères minimum, 72 octets UTF-8 maximum).
- Le journal du seeder n'affiche plus le mot de passe.
- Les trois utilitaires locaux `FixDB`, `Script` et `CheckDB` lisent `DATABASE_PASSWORD` et s'arrêtent clairement si cette variable est absente. Aucun secret de remplacement n'est codé dans les sources.
- `.env.example` indique comment fournir un secret de démonstration local distinct. Il ne contient qu'une valeur de remplacement.

## État de déploiement et vérification

Le dépôt ne contient pas de fichier `docker-compose.yml` ou `compose.yml` suivi par Git ; les fichiers de déploiement présents ne définissent donc pas de mot de passe par défaut à modifier dans Compose. Le mot de passe de démonstration n'est requis que si le seeder de développement est explicitement activé. Les profils d'exécution et les seeders en production sont traités dans le chantier suivant.

Les sources compilent et les trois fichiers YAML de configuration se parsènt correctement. Les utilitaires `FixDB`, `Script` et `CheckDB` n'ont pas été lancés : ils exécutent ou inspectent des opérations PostgreSQL et leur base cible n'a pas été vérifiée. Aucun test ou seed de données n'a été exécuté.

## Limite

Les secrets réellement configurés dans les environnements d'exploitation ne sont pas consultables depuis le dépôt. Ils doivent être gérés dans l'environnement de déploiement et ne doivent pas être recopiés dans `.env.example`.
