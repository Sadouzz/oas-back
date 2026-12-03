package sn.oas.facturation.features.avoirTTC.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import sn.oas.facturation.features.facturation.dto.LigneFacturationMainDoeuvreRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationPieceRequest;

import java.util.List;

@Data
public class AvoirTTCCreateRequest {
    @NotNull(message = "L'identifiant de la facture d'origine est obligatoire")
    private Long factureId;
    private Double kilometrage;
    private String remarque;
    private List<LigneFacturationPieceRequest> lignesPieces;
    private List<LigneFacturationMainDoeuvreRequest> lignesMainDoeuvres;
}
