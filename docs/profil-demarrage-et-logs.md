Auteur : Codex | Date : 2026-12-10 | Action : Sécuriser le profil de démarrage et les logs de production

# Profil de démarrage et journaux

## Comportement retenu

Le profil est choisi avec `SPRING_PROFILES_ACTIVE` (ou l'ancien alias `SPRING_ACTIVE_PROFILE`). Quand aucune des deux variables n'est définie, le profil de repli est désormais `prod`. Pour une utilisation locale, `.env.example` sélectionne explicitement `dev`.

Le profil `prod` désactive explicitement les seeders et l'affichage SQL, limite Spring Security à `INFO` et Hibernate SQL/bind parameters à `WARN`. Le profil `dev` conserve les journaux SQL/TRACE de diagnostic. Les trois seeders restent restreints à `@Profile("dev")` et nécessitent également `app.seed.enabled=true`.

## Vérifications et portée

- Inspection de `application.yml`, `application-dev.yml`, `application-prod.yml`, des seeders, du README et de l'exemple `.env`.
- Les tests sélectionnent explicitement leur contexte dans `application-test.yml` ou via les annotations/propriétés de test ; la configuration de profil par défaut ne doit donc pas les basculer vers `dev`.
- Le repli `prod` évite le démarrage silencieux avec les réglages locaux si une plateforme omet le profil. L'opérateur peut toujours sélectionner explicitement un profil via l'environnement.

## Limite

La configuration effective des plateformes hébergées n'est pas accessible depuis le dépôt. Les variables de profil actuellement définies sur chaque service doivent être vérifiées au déploiement. Les environnements locaux qui ne copient pas `.env.example` doivent maintenant définir `SPRING_PROFILES_ACTIVE=dev` explicitement.
