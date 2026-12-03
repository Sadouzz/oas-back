package sn.oas.facturation.features.facturation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentRetournableResponseDto {
    private Long documentId;
    private String numero;
    private String typeDocument; // "FACTURE" ou "NOTE_DE_PRIX"
    private LocalDateTime dateCreation;

    private Long clientId;
    private String clientNom;
    private Long vehiculeId;
    private String immatriculation;
    private String marque;
    private String modele;
    private Double kilometrage;

    private BigDecimal montantHT;
    private BigDecimal montantTVA;
    private BigDecimal montantTimbre;
    private BigDecimal montantTTC;
    private BigDecimal montantTotal;
    private BigDecimal montantPaye;
    private BigDecimal resteAPayer;

    private Boolean tvaApplicable;
    private BigDecimal tauxTvaEffectif;
    private BigDecimal timbreFiscalRate;
    private BigDecimal tauxRemiseClient;

    private List<LignePieceRetournableDto> lignesPieces;
    private List<LigneMainDoeuvreRetournableDto> lignesMainDoeuvres;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LignePieceRetournableDto {
        private Long ligneSourceId;
        private Long pieceId;
        private String designationPiece;
        private String referencePiece;
        private Boolean isCustom;
        private Integer prixUnitaire;
        private BigDecimal tauxRemise;
        private Integer quantiteFacturee;
        private Integer quantiteDejaRetournee;
        private Integer quantiteRestante;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LigneMainDoeuvreRetournableDto {
        private Long ligneSourceId;
        private Long mainDoeuvreId;
        private String descriptionMainDoeuvre;
        private Integer tarifHoraire;
        private BigDecimal tauxRemise;
        private Integer nbreHeureFacture;
        private Integer nbreHeureDejaRetourne;
        private Integer nbreHeureRestant;
    }
}
