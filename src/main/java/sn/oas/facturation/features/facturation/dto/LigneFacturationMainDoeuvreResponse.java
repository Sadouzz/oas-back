package sn.oas.facturation.features.facturation.dto;

import java.time.LocalDateTime;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class LigneFacturationMainDoeuvreResponse {
    /** Ligne du document d'origine (uniquement pour les lignes d'avoir). */
    private Long ligneSourceId;
    private Long id;
    private Long mainDoeuvreId;
    private String descriptionMainDoeuvre;
    private Integer nbreHeure;
    private Integer tarifHoraire;
    private Integer montantTotal;
    private Double tauxRemise;
    private LocalDateTime dateHeureSaisie;
}
