Auteur : Codex | Date : 2026-12-23 | Action : documenter la décision dans le mail automatique et les liens locaux

# Décision d'un proforma par e-mail

## Parcours

- Le bouton **Email** de l'étape Proforma appelle `POST /api/proformas/{id}/email-decision`. Le backend envoie le PDF et deux liens : accepter ou refuser.
- L'API ne confirme l'envoi qu'après acceptation du message par le serveur SMTP; la génération du PDF et les erreurs SMTP remontent à l'interface.
- La première publication automatique du proforma, y compris à sa création depuis un OR, envoie le PDF et les mêmes liens Accepter et Refuser. L'envoi est déclenché après validation de la transaction qui enregistre ces liens.
- Chaque lien ouvre `/proforma-decision?token=…`. L'ouverture affiche le proforma et le choix visé, sans modifier les données. Le client confirme ensuite explicitement son choix; seul le `POST /api/proformas/email-decision/{token}` change le statut.
- À l'acceptation, le proforma passe à `ACCEPTE`, les contrôles métier existants s'appliquent et le client reçoit un e-mail de confirmation. Au refus, le statut passe à `REJETE`, l'équipe est notifiée et le client reçoit également une confirmation.

## Sécurité et expiration

- Les liens sont des JWT signés avec un type dédié, liés au client, à son adresse e-mail, au proforma et à l'action. Ils expirent après sept jours.
- La lecture du lien n'effectue aucune action : les scanners de liens des messageries ne peuvent donc pas accepter ou refuser à la place du client.
- Le backend n'envoie le lien qu'à l'adresse e-mail déjà enregistrée sur le client. Une modification du proforma invalide les liens précédents. Un nouvel envoi invalide les liens du précédent e-mail.
- Le proforma doit être visible et en attente au moment de l'affichage et de la confirmation du choix.

## Configuration

Le backend local sélectionne `SPRING_PROFILES_ACTIVE=dev` et `APP_FRONTEND_URL=http://localhost:4200`. Le profil `dev` définit aussi les origines CORS locales. Le service hébergé utilise le profil `prod`, dont l'URL frontend par défaut est `https://oas-senegal.com` et dont les origines CORS par défaut sont les domaines publics. Ne mélangez pas ces paramètres entre environnements.

Angular utilise `environment.ts` et l'API locale pour le développement, puis `environment.prod.ts` et l'API publique pour le build de production. Après un changement de configuration backend, les nouveaux liens exigent un redémarrage du service et un nouvel envoi du proforma. Les liens déjà envoyés gardent leur ancienne origine.
