Auteur : Codex | Date : 2026-12-10 | Action : documenter la politique des mots de passe

# Politique des mots de passe

## Règle applicable aux nouveaux mots de passe

Tout mot de passe choisi lors d'une inscription, de la création d'un compte ou d'un changement doit contenir au moins 15 caractères. Aucun mélange obligatoire de majuscules, chiffres ou symboles n'est imposé: les utilisateurs peuvent choisir une phrase de passe.

La longueur maximale est de 72 octets UTF-8. Cette limite évite que BCrypt tronque silencieusement le secret soumis. L'interface borne la saisie à 72 caractères; pour des caractères multioctets, le contrôle serveur en octets est la référence.

Le minimum de 15 caractères reprend le seuil NIST SP 800-63B-4 pour un mot de passe utilisé comme facteur unique. OAS n'expose pas de parcours MFA dans le périmètre analysé.

## Parcours couverts

- Inscription client via `/api/auth/signup`.
- Création d'utilisateur via `/api/users/create`, y compris les comptes techniciens créés via `TechnicienServiceImpl`.
- Changement de mot de passe via les routes `/api/auth/.../change-password` et `/api/users/me/change-password`.
- Création directe de client: un mot de passe fourni est validé selon la règle commune. Si aucun mot de passe n'est fourni, un secret aléatoire UUID de 36 caractères est généré.

Les mots de passe sont comparés et enregistrés sans suppression des espaces en début ou fin. Le stockage continue d'utiliser BCrypt.

## Compatibilité des comptes existants

Aucun mot de passe existant n'est modifié et aucune réinitialisation forcée n'est déclenchée. Les utilisateurs gardent leur mot de passe actuel pour se connecter; la nouvelle règle s'applique à la prochaine inscription ou au prochain changement. Le formulaire de connexion garde donc la validation minimale historique et ne bloque pas les comptes existants.

## Références

- NIST SP 800-63B-4, section 3.1.1.2: [Digital Identity Guidelines](https://pages.nist.gov/800-63-4/sp800-63b.html).
- Le contrôle de longueur fait partie du contrôle serveur commun `PasswordPolicy`; la validation Angular n'est qu'une aide UX et ne remplace pas ce contrôle.
