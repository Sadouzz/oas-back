Auteur : Codex | Date : 2026-12-10 | Action : Documenter les validations et les limites des uploads

# Sécurité des fichiers téléversés

## Parcours couverts

Les uploads directs utilisent `GET /api/media/signature` avant l’envoi du navigateur à Cloudinary. Le serveur n’émet la signature que pour les dossiers autorisés au rôle courant et signe aussi `allowed_formats`. Les formats proposés varient selon le dossier : médias courants, diagnostics, documents d’ordre de travail, ou images de modèles PDF. Le frontend transmet les mêmes formats signés à Cloudinary; une modification locale du champ `accept` ne peut pas élargir ce que la signature permet.

Les uploads multipart de documents d’ordre de travail sont validés par `DocumentUploadValidator` avant tout envoi à Cloudinary. Le nom est réduit au fichier final, l’extension est limitée à JPG/JPEG/PNG/WEBP/PDF/DOCX/TXT/XLSX, et le contenu binaire est vérifié. Les DOCX/XLSX doivent contenir leurs fichiers OOXML attendus; l’expansion est plafonnée à 25 Mo et à 1 000 entrées. Les formats image/PDF doivent correspondre à leurs signatures. Le type documentaire transmis par le client doit correspondre au type détecté.

## Limites de taille

- Multipart OAS : 10 Mio par fichier, 12 Mio par requête pour inclure l’enveloppe multipart; une taille dépassée retourne HTTP 413 avec un message contrôlé.
- Uploads directs Cloudinary : plafond côté Cloudinary compte au 10 décembre 2026 : image 10 Mio, fichier raw 10 Mio, vidéo 100 Mio. Le client vérifie la limite avant l’envoi pour fournir un retour rapide; Cloudinary reste l’application côté serveur de ces plafonds.
- Les pièces de documents OT sont limitées à 10 Mio quel que soit le parcours direct ou multipart. Les vidéos ne sont pas autorisées pour ces pièces.

## Resource type et suppression

L’upload multipart OT choisit le type Cloudinary `image` pour une photo et `raw` pour PDF/documents, au lieu de laisser l’API décider implicitement avec `auto`. La suppression utilise le même type déduit de la catégorie du document.

## Contrôles à maintenir

Les contrôles de rôle et de dossier restent en vigueur. Un ajout de format doit mettre à jour ensemble la liste de la signature, le sélecteur frontend, le validateur multipart et les tests. Les plafonds directs suivent le compte Cloudinary; ils ne sont pas une limite personnalisable par upload preset.
