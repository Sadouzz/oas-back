Auteur : Codex | Date : 2026-12-10 | Action : Restreindre CORS et renforcer les en-têtes du frontend

# CORS et en-têtes de sécurité

## Origines autorisées

- En `dev`, la liste par défaut se limite à `http://localhost:4200` et `http://localhost:5173`. Une configuration locale peut la remplacer avec `CORS_ORIGINS`.
- En `prod`, seules les origines frontend `https://oas-senegal.com` et `https://www.oas-senegal.com` sont autorisées par défaut ; l'hôte API n'est pas une origine de navigateur à autoriser.
- Les quatre contrôleurs qui déclaraient `@CrossOrigin("*")` ont été alignés sur la politique centrale. Cette suppression évite que l'ajout local permissif se combine à la politique globale : Spring combine généralement les origines de ces deux niveaux de manière additive ([documentation Spring](https://docs.spring.io/spring/reference/7.0/web/webmvc-cors.html)). Le même réglage d'origines est utilisé pour les endpoints WebSocket.

## Reverse proxy et politique CSP

`oas-front/nginx.conf` émet les en-têtes `Strict-Transport-Security`, `Content-Security-Policy`, `Referrer-Policy`, `X-Frame-Options` et `X-Content-Type-Options` sur les réponses, y compris les erreurs. La directive `X-XSS-Protection` obsolète a été retirée.

La CSP autorise les scripts uniquement depuis la même origine. Le shim `global` précédemment inline est maintenant servi comme `/assets/global-shim.js`. Les styles inline restent autorisés pour les composants Angular ; les images et médias externes utilisent des URL HTTPS. Les connexions sont limitées à l'application, l'API OAS, l'API d'upload Cloudinary et le WebSocket OAS.

HSTS est émis avec un an sans `includeSubDomains`. Les navigateurs ne le mémorisent qu'après une réponse reçue sur HTTPS. Nginx dans le dépôt n'écoute que sur le port 80 ; le proxy TLS public est externe à ce dépôt et doit transmettre cet en-tête.

## Vérifications et limites

- Build Angular de production réussi ; `assets/global-shim.js` est inclus dans les actifs de compilation. Les avertissements existants de bundle (813,41 kB pour un budget de 750 kB) et d'import inutilisé `RouterLink` subsistent.
- Build backend réussi avec tests ignorés ; `git diff --check` réussi dans les deux modules.
- Le dépôt ne fournit pas de binaire Nginx dans l'environnement de travail : `nginx -t` n'a pas pu être exécuté. Aucun déploiement ni test navigateur en production n'a été réalisé.
- Les valeurs CORS réellement surchargées par les services hébergés et la terminaison HTTPS externe doivent être contrôlées sur la plateforme de déploiement.
