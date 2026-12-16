# Migration historique sur le VPS

Le workflow **Migration historique OAS** s’exécute depuis GitHub Actions sur la
branche `main`. Il utilise les accès SSH et GHCR du déploiement OAS existant.
Le dump est livré chiffré dans l’image dédiée. Sa clé est dans le secret GitHub
`OAS_LEGACY_DUMP_KEY`. Le script déchiffre le fichier uniquement dans le dossier
privé du VPS et vérifie l’empreinte du fichier avant de lancer l’import.

La base est découverte depuis les variables du backend en cours d’exécution.
Le conteneur de migration utilise le même réseau. Le garage cible est le garage
d’identifiant 1. Le workflow s’arrête si ce garage n’existe pas ou si la connexion
ne peut pas être déterminée avec certitude.

Lancer avec `check_only` activé pour vérifier la cible en lecture seule.
Désactiver ensuite cette option pour lancer l’import. Le workflow crée une
sauvegarde avant les écritures. Si nécessaire, il corrige la clé fournisseur
uniquement lorsque les bons existants n’ont aucun fournisseur rattaché. Puis il
exécute les 17 lots et relit les résultats. Les journaux détaillés restent dans
`~/oas-legacy-migration` sur le VPS. GitHub affiche l’étape et les compteurs.

## Rapport des clients candidats au doublon

Pour produire hors ligne le rapport final des collisions de clients relevées
dans le dump, exécuter :

```bash
python3 ops/legacy-migration/migrate_legacy_mysql_dump.py \
  --dump /chemin/vers/le-dump.sql \
  --client-duplicate-report > rapport-doublons-clients.json
```

Cette commande lit la table source `client` et écrit un rapport JSON sur la
sortie standard. Elle ne se connecte pas à PostgreSQL et ne modifie aucune
donnée. Le rapport liste les groupes partageant un identifiant source, un code
client, un téléphone ou un e-mail après suppression des espaces périphériques
et comparaison sans distinction de casse. La valeur `-` du code client est
ignorée, comme dans le mapping de migration.

Une collision est un candidat à examiner, pas une preuve d'identité : un
téléphone ou une adresse e-mail peut être partagé. Le rapport n'effectue aucune
fusion et ne compare pas le dump aux clients déjà présents dans OAS. Il contient
des données personnelles ; le fichier généré doit donc rester dans un espace
de stockage autorisé et ne pas être ajouté au dépôt.
