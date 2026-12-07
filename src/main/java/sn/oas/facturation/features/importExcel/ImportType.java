package sn.oas.facturation.features.importExcel;

import java.util.List;
import java.util.Locale;

/**
 * Entités importables depuis Excel et description de leurs colonnes.
 * L'ordre des colonnes du modèle suit l'ordre de déclaration ; à l'import, les colonnes
 * sont retrouvées par leur en-tête (l'ordre peut donc changer dans le fichier).
 */
public enum ImportType {

    CLIENTS("clients", "Clients", List.of(
            new Colonne("prenom", "Prénom", true, "Prénom du client (ou du contact pour une entreprise).", "Ousmane"),
            new Colonne("nom", "Nom", true, "Nom du client.", "SADJO"),
            new Colonne("telephone", "Téléphone", true, "Numéro avec indicatif de préférence. Doit être unique.", "+221772851451"),
            new Colonne("email", "Email", false, "Adresse email. Doit être unique si renseignée.", "client@exemple.sn"),
            new Colonne("adresse", "Adresse", false, "Adresse du client.", "Dakar, Plateau"),
            new Colonne("typeClient", "Type client", false, "PARTICULIER (par défaut) ou ENTREPRISE.", "PARTICULIER"),
            new Colonne("raisonSociale", "Raison sociale", false, "Obligatoire pour une ENTREPRISE.", ""),
            new Colonne("ninea", "NINEA", false, "Obligatoire pour une ENTREPRISE.", ""),
            new Colonne("emailEntreprise", "Email entreprise", false, "Obligatoire pour une ENTREPRISE.", ""),
            new Colonne("telephoneEntreprise", "Téléphone entreprise", false, "Obligatoire pour une ENTREPRISE.", ""),
            new Colonne("adresseEntreprise", "Adresse entreprise", false, "Obligatoire pour une ENTREPRISE.", "")
    )),

    VEHICULES("vehicules", "Véhicules", List.of(
            new Colonne("immatriculation", "Immatriculation", true, "Doit être unique.", "DK-1234-AB"),
            new Colonne("marque", "Marque", true, "Marque du véhicule.", "Toyota"),
            new Colonne("modele", "Modèle", true, "Modèle du véhicule.", "Corolla"),
            new Colonne("annee", "Année", false, "Année de mise en circulation (ex : 2018).", "2018"),
            new Colonne("kilometrage", "Kilométrage", false, "Kilométrage actuel, nombre positif.", "85000"),
            new Colonne("numeroChassis", "N° châssis", false, "Doit être unique si renseigné.", "JTDBR32E720123456"),
            new Colonne("client", "Client", true,
                    "Propriétaire : téléphone, email ou matricule (CLT-00001) d'un client existant.", "+221772851451")
    )),

    PIECES("pieces", "Pièces", List.of(
            new Colonne("type", "Type", true, "PDP (pièce en stock), PDG (pièce générique) ou PDS (pièce spécifique).", "PDP"),
            new Colonne("reference", "Référence", true, "Référence unique dans le garage.", "FLT-HUILE-001"),
            new Colonne("designation", "Désignation", true, "Désignation unique dans le garage.", "Filtre à huile Toyota"),
            new Colonne("categorie", "Catégorie", true, "Nom d'une catégorie de pièces existante.", "Filtration"),
            new Colonne("depot", "Dépôt", false, "Nom du dépôt (PDP). Ignoré pour les PDG.", "Magasin principal"),
            new Colonne("stockMagasin", "Stock magasin", false, "Quantité en stock. Obligatoire pour une PDP.", "10"),
            new Colonne("prixUnitaire", "Prix unitaire", false, "Prix de vente unitaire (F CFA). Obligatoire pour une PDP.", "7500"),
            new Colonne("prixGros", "Prix de gros", false, "Prix d'achat / de gros (F CFA).", "5000"),
            new Colonne("pourcentage", "Pourcentage", false, "Marge en %.", "50"),
            new Colonne("seuilMinimum", "Seuil minimum", false, "Seuil d'alerte de stock.", "2")
    ));

    public record Colonne(String cle, String libelle, boolean obligatoire, String description, String exemple) {
        public String entete() {
            return obligatoire ? libelle + " *" : libelle;
        }
    }

    private final String slug;
    private final String libelle;
    private final List<Colonne> colonnes;

    ImportType(String slug, String libelle, List<Colonne> colonnes) {
        this.slug = slug;
        this.libelle = libelle;
        this.colonnes = colonnes;
    }

    public String slug() { return slug; }
    public String libelle() { return libelle; }
    public List<Colonne> colonnes() { return colonnes; }

    public static ImportType fromSlug(String value) {
        String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        for (ImportType t : values()) {
            if (t.slug.equals(v) || t.name().equalsIgnoreCase(v)) return t;
        }
        throw new sn.oas.facturation.shared.exception.BadRequestException("Type d'import inconnu : " + value + " (attendu : clients, vehicules ou pieces).");
    }
}
