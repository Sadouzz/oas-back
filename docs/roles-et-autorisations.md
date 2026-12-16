Auteur : Codex | Date : 2026-12-10 | Action : Documenter la convention commune des rôles et des autorisations

# Rôles et autorisations serveur

## Convention des rôles

Les rôles métier restent stockés sous leur nom existant (`AGENT`, `CLIENT`, `TECHNICIEN`, etc.). Lorsqu’un compte est chargé pour l’authentification, son autorité Spring Security prend toujours la forme `ROLE_<NOM>`. `RoleAuthorities` fournit cette forme aux comptes et aux vérifications internes.

Les règles de routes utilisent `hasRole` et `hasAnyRole`, qui appliquent le préfixe `ROLE_`. Les anciennes autorisations qui acceptaient en parallèle `ROLE_X` et `X` ont été ramenées à cette convention. Un rôle nu comme `CLIENT` n’est pas une autorité Spring valide.

## Rôles et permissions métier

- `WebSecurityConfig` applique les frontières générales par famille de routes (public, administration, technicien, client, personnel).
- Les contrôleurs utilisent `hasRole`/`hasAnyRole` pour les frontières de rôles et `GarageAccess.allowed('<PERMISSION>')` pour les permissions fines de l’application.
- `GarageAccess` applique les permissions par défaut définies par `GaragePermission` et les éventuels remplacements autorisés pour un Agent.
- Les services doivent encore vérifier la propriété de la ressource et son garage. Une permission de rôle ne remplace pas l’isolation multi-tenant ni la validation métier.
- Le frontend peut masquer des actions selon le rôle ou la permission pour guider l’utilisateur ; seule la décision serveur protège les données.

## Portée et compatibilité

Cette convention ne renomme aucun rôle métier ni n’altère les comptes existants. Le filtre JWT recharge l’utilisateur depuis la base et récupère ses autorités canoniques ; les anciennes chaînes sans préfixe ne constituent pas un format de session à migrer. Toute nouvelle règle serveur doit utiliser `hasRole`/`hasAnyRole` pour les rôles et `GarageAccess` pour les permissions applicatives.
