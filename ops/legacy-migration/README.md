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
