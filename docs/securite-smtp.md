Auteur : Codex | Date : 2026-12-10 | Action : Retirer la confiance TLS SMTP globale

# Sécurisation TLS SMTP

## État

Les profils `dev` et `prod` utilisent SMTP sur le port 587 avec STARTTLS activé et obligatoire. La propriété `mail.smtp.ssl.trust="*"`, qui acceptait tout certificat présenté, a été retirée. La vérification d'identité du serveur est explicitement activée avec `mail.smtp.ssl.checkserveridentity=true`. La validation de la chaîne s'appuie sur les autorités de certification approuvées par la JVM ; aucun certificat, secret ou truststore spécifique n'a été ajouté au dépôt.

## Vérifications

- La négociation STARTTLS avec le serveur par défaut `smtp.gmail.com:587` a abouti en TLS 1.3.
- OpenSSL a validé la chaîne de certificats ainsi que le nom `smtp.gmail.com` (`Verification: OK`).
- Aucun courriel n'a été envoyé : les identifiants SMTP ne sont pas configurés dans l'environnement local.
- Le serveur réellement utilisé par un déploiement peut être remplacé par `MAIL_HOST`. Cet hôte de déploiement n'est pas disponible dans l'environnement local ; sa chaîne et son nom doivent être vérifiés au déploiement. Un serveur utilisant une autorité privée devra être provisionné avec sa CA de confiance hors du dépôt.

## Résultat

Une connexion au serveur SMTP avec un certificat non fiable ou dont le nom ne correspond pas à l'hôte doit échouer au lieu d'être acceptée implicitement. STARTTLS reste requis, ce qui empêche une connexion SMTP en clair si le serveur ne propose pas cette capacité.
