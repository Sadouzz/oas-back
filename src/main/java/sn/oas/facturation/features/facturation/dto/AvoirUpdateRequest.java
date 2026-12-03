package sn.oas.facturation.features.facturation.dto;

import jakarta.validation.Valid;
import lombok.Data;

import java.util.List;

/**
 * Modification d'un avoir (HT ou TTC). Les listes de lignes représentent l'état final voulu
 * de l'avoir : une ligne absente est retirée, une nouvelle ligne est ajoutée.
 * Chaque ligne référence sa ligne du document source via {@code ligneSourceId}
 * (ou l'{@code id} d'une ligne déjà présente sur l'avoir).
 */
@Data
public class AvoirUpdateRequest {
    private Double kilometrage;
    private String remarque;
    @Valid
    private List<LigneFacturationPieceRequest> lignesPieces;
    @Valid
    private List<LigneFacturationMainDoeuvreRequest> lignesMainDoeuvres;
}
