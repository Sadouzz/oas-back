Auteur : Codex | Date : 2026-12-03 | Action : Documenter les accès par défaut mis à jour

# Accès par défaut

- L’agent consulte le catalogue de main-d’œuvre. Les écritures sur le catalogue et ses catégories sont réservées au super-agent et au Master.
- L’agent magasin retrouve les bons de commande dans Réapprovisionnement. Il peut préparer les bons de sortie et retourner des pièces. La validation reste réservée au chef d’atelier, au super-agent et au Master.
- Le chef d’atelier accède aux bons de sortie et consulte l’historique des mouvements. Les mouvements manuels et les comptages de stock sont réservés au magasinier, au super-agent et au Master.
- Le Master peut gérer les comptes agents de son garage. La gestion des comptes Master et super-agent reste réservée au super-agent. La mise à jour des taux globaux de TVA et de timbre est réservée au super-agent. L’inscription publique crée uniquement des comptes clients.
- Le technicien affecté aux travaux peut signaler leur fin depuis son portail. Le signalement est enregistré dans les remarques du dossier et visible depuis le récapitulatif de l’ordre de travail. La validation du bon de sortie et la clôture de l’ordre suivent le parcours atelier habituel.

## Limite du périmètre Master

Le contrôle explicite par garage couvre la gestion des comptes. Les lectures et mutations métier par identifiant, notamment les ordres de travail, bons de commande et factures, demandent une vérification d’isolation distincte. Le filtrage des listes par garage ne suffit pas à valider ces accès.

## Exceptions individuelles

Le super-agent et le Master peuvent enregistrer des exceptions lors de la création ou de la modification d’un compte agent. Une option hérite du rôle quand aucune exception n’existe. Une exception explicite autorise ou refuse l’action. Le Master est limité aux agents de son garage et aux droits dont il dispose. Les écritures sur le catalogue global de main-d’œuvre restent réservées à ses administrateurs. Les comptes clients ne portent aucune exception. Les droits effectifs sont réévalués par le serveur à chaque requête et transmis à Angular lors de la connexion ou du renouvellement de session.

Le catalogue comprend des actions de facturation et de paiement, les achats et réceptions, les bons de sortie, le stock, les fiches atelier, les ordres et diagnostics, les clients et véhicules, les rendez-vous, les techniciens et des réglages métier. Les autorisations de compte et de garage qui protègent l’administration restent imposées côté serveur. L’API du portail client et ses contrôles de propriété suivent leur parcours dédié. Les opérations du portail technicien restent liées à ses affectations.

Pour autoriser un magasinier à établir des proformas, ouvrir **Droits personnalisés → Proformas**, puis autoriser **Consulter** et **Créer**. Les actions Valider, Envoyer, Convertir et Supprimer gardent chacune leur réglage. Le droit de consulter donne accès à l’écran. Créer donne accès à l’action de création. Les exceptions sont enregistrées par utilisateur et ne changent pas les valeurs par défaut du rôle.

Le contrôle par garage est explicite sur les accès par identifiant migrés dans les services documentaires et d’atelier. La vérification des données plus anciennes, des écrans transverses et des parcours qui enchaînent plusieurs actions reste nécessaire avant de conclure à un cloisonnement complet.
