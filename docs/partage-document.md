Auteur : Codex | Date : 2026-12-14 | Action : documenter le partage protégé des factures et notes de prix

# Partage de documents par WhatsApp

Le parcours agent prépare un PDF à partir du document du garage actif avec la permission de lecture correspondante. WhatsApp reçoit un message prérempli contenant le lien et le code. L’agent envoie le message depuis WhatsApp.

Le lien contient un identifiant aléatoire dans le fragment de l’URL. La page publique transmet cet identifiant, le téléphone et le code dans le corps de la demande de vérification. Le serveur conserve l’empreinte de l’identifiant et vérifie le téléphone et le code via une seule empreinte BCrypt. Un numéro sénégalais local de neuf chiffres est traité comme un numéro préfixé par 221.

Le lien expire après 24 heures, avec cinq tentatives au total. Un téléchargement réussi consomme le lien. Le contrôle et la consommation verrouillent la ligne dans une même transaction. L’instantané PDF reste associé au garage et au document qui étaient autorisés à la création. Les instantanés expirés sont purgés périodiquement. Le message transféré contient toujours le lien et son code, et le destinataire doit aussi connaître le numéro attendu.

Les routes de création sont `POST /api/document-shares/factures/{id}` et `POST /api/document-shares/notes/{id}`. La vérification publique appelle `POST /api/document-shares/verification` et reçoit directement le PDF en cas de succès.
