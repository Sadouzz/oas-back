package sn.oas.facturation.features.avoirHT.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import sn.oas.facturation.features.facturation.dto.LigneFacturationMainDoeuvreRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationPieceRequest;

import java.util.List;

@Data
public class AvoirHTCreateRequest {
    @NotNull(message = "L'identifiant de la note de prix d'origine est obligatoire")
    private Long noteDePrixId;
    private Double kilometrage;
    private String remarque;
    private List<LigneFacturationPieceRequest> lignesPieces;
    private List<LigneFacturationMainDoeuvreRequest> lignesMainDoeuvres;
}
