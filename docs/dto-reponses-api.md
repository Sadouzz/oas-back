Auteur : Codex | Date : 2026-12-10 | Action : Documenter les contrats de réponse API pour les ressources auditées

# Contrats de réponse API — ressources auditées

## Objectif

Les contrôleurs exposent des DTO de réponse dédiés au lieu de sérialiser directement les entités JPA pour les parcours véhicule, technicien, client, marketplace et blog couverts par le chantier d'audit. Cela évite de rendre accessibles par accident des champs internes ou des relations persistées non prévues pour l'écran.

## Contrats retenus

- **Véhicules** : `VehiculeListResponse` pour les détails, créations et modifications du parcours CRM; les vues portail client et historique gardent leurs DTO spécialisés. Le résumé client inclus reste limité aux informations utiles.
- **Techniciens** : `TechnicienListResponse` pour les détails, mutations et profil du portail technicien. Le DTO n'expose pas les champs d'état interne ni la relation garage complète.
- **Produits marketplace** : `ProduitListResponse` pour les lectures et mutations (création, mise à jour, archivage et disponibilité).
- **Blog** : `BlogPostListResponse` expose les champs éditoriaux et un nombre de commentaires; `BlogCommentResponse` expose l'auteur public et la réaction, sans email d'auteur ni entité parente complète.
- **Clients** : `ClientListResponse` porte les données CRM générales. Les échéances et coordonnées bancaires restent sur l'endpoint financier protégé par `CUSTOMER_FINANCE_READ`, et ne sont pas envoyées dans la réponse CRM générale.

## Chargements et performances

- Les nombres de véhicules clients sont calculés par agrégation SQL groupée pour les listes paginées/récentes, au lieu de charger les collections de véhicules client par client.
- Le nombre de commentaires du blog vient d'une projection avec agrégation; le service peut aussi utiliser le `COUNT` ciblé par article. Les listes n'initialisent donc pas toutes les collections de commentaires.
- Les routes paginées restent paginées; ce chantier ne change pas le format de pagination.

## Compatibilité frontend

Le frontend continue d'utiliser les champs nécessaires aux écrans concernés. Les champs de finances client sont récupérés à la demande depuis la route dédiée pour les formulaires qui les modifient ou les affichent; le modèle Angular de liste ne les conserve plus comme champs ordinaires.

## Périmètre

Cette documentation couvre les ressources identifiées dans le ticket d'audit. Elle ne prétend pas que toutes les API OAS ont déjà migré vers des DTO; les autres réponses doivent être auditées selon le même principe au fur et à mesure.
