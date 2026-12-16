package sn.oas.facturation.features.piecedetache.dto;

public record LigneInventaire(Long id, String designation, String reference, String categorie,
        Double stockMagasin, Double stockAtelier, Double qteReelle, Double seuilMinimum) {}
