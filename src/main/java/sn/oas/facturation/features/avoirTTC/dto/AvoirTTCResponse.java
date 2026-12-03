package sn.oas.facturation.features.avoirTTC.dto;

import lombok.Builder;
import lombok.Data;
import sn.oas.facturation.features.facturation.dto.LigneFacturationMainDoeuvreResponse;
import sn.oas.facturation.features.facturation.dto.LigneFacturationPieceResponse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class AvoirTTCResponse {
    private Long id;
    private String numero;
    private LocalDateTime dateCreation;
    private Long factureId;
    private String factureNumero;

    private BigDecimal montantHT;
    private BigDecimal montantTVA;
    private Boolean tvaApplicable;
    private BigDecimal montantTTC;
    private BigDecimal montantTimbre;
    private BigDecimal montantTotal;
    private BigDecimal tauxRemiseClient;
    private BigDecimal montantRemiseClient;

    private String agentNom;
    private String remarque;
    private Double kilometrage;

    private Long clientId;
    private String clientNom;

    private Long vehiculeId;
    private String immatriculation;
    private String marque;
    private String modele;
    private Integer annee;

    private String numeroBonDeCommande;

    private List<LigneFacturationPieceResponse> lignesPieces;
    private List<LigneFacturationMainDoeuvreResponse> lignesMainDoeuvres;

    public static AvoirTTCResponse from(sn.oas.facturation.features.avoirTTC.data.entity.AvoirTTC a) {
        if (a == null) return null;
        var facture = a.getFacture();
        var client = a.getClient();
        if (client == null && facture != null) {
            client = facture.getClient();
        }
        if (client == null && a.getOrdreReparation() != null) {
            client = a.getOrdreReparation().getClient() != null ? a.getOrdreReparation().getClient()
                    : a.getOrdreReparation().getVehicule() != null ? a.getOrdreReparation().getVehicule().getClient() : null;
        }

        var vehicule = a.getVehicule();
        if (vehicule == null && facture != null) {
            vehicule = facture.getVehicule();
        }
        if (vehicule == null && a.getOrdreReparation() != null) {
            vehicule = a.getOrdreReparation().getVehicule();
        }

        BigDecimal total = a.getMontantTotal() != null ? a.getMontantTotal() : a.getMontantTTC();

        return AvoirTTCResponse.builder()
                .id(a.getId())
                .numero(a.getNumero())
                .dateCreation(a.getDateCreation())
                .factureId(facture != null ? facture.getId() : null)
                .factureNumero(facture != null ? facture.getNumero() : null)
                .montantHT(a.getMontantHT())
                .montantTVA(a.getMontantTVA())
                .tvaApplicable(a.getTvaApplicable())
                .montantTTC(a.getMontantTTC())
                .montantTimbre(a.getMontantTimbre())
                .montantTotal(total)
                .tauxRemiseClient(a.getTauxRemiseClient())
                .montantRemiseClient(a.getMontantRemiseClient())
                .agentNom(a.getAgent() != null ? (a.getAgent().getFirstName() + " " + a.getAgent().getLastName()).trim() : null)
                .remarque(a.getRemarque())
                .kilometrage(a.getKilometrage())
                .clientId(client != null ? client.getId() : null)
                .clientNom(client != null ? (client.getFirstName() + " " + client.getLastName()).trim() : null)
                .vehiculeId(vehicule != null ? vehicule.getId() : null)
                .immatriculation(vehicule != null ? vehicule.getImmatriculation() : null)
                .marque(vehicule != null ? vehicule.getMarque() : null)
                .modele(vehicule != null ? vehicule.getModele() : null)
                .annee(vehicule != null ? vehicule.getAnnee() : null)
                .numeroBonDeCommande(a.getBonDeCommande() != null ? a.getBonDeCommande().getNumero() : null)
                .lignesPieces(sn.oas.facturation.shared.OrdreAffichageLignes.plusRecentesEnPremier(
                        a.getLignesFacturationPieces(), sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece::getId)
                        .stream()
                        .map(lp -> {
                            BigDecimal brut = BigDecimal.valueOf((long) lp.getQuantite() * lp.getPrix());
                            BigDecimal remise = lp.getTauxRemise() != null ? lp.getTauxRemise() : BigDecimal.ZERO;
                            int net = brut.multiply(BigDecimal.valueOf(100).subtract(remise))
                                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                                    .intValue();
                            return LigneFacturationPieceResponse.builder()
                                    .id(lp.getId())
                                    .ligneSourceId(lp.getLigneSourceId())
                                    .dateHeureSaisie(lp.getDateHeureSaisie())
                                    .pieceId(lp.getPiece() != null ? lp.getPiece().getId() : null)
                                    .designationPiece(lp.getPiece() != null ? lp.getPiece().getDesignation()
                                            : lp.getDesignationPds())
                                    .isCustom(lp.getIsCustom())
                                    .designationPds(lp.getDesignationPds())
                                    .quantite(lp.getQuantite())
                                    .prix(lp.getPrix())
                                    .tauxRemise(remise.doubleValue())
                                    .montantTotal(net)
                                    .build();
                        })
                        .toList())
                .lignesMainDoeuvres(a.getLignesFacturationMainDoeuvres() == null ? List.of()
                        : a.getLignesFacturationMainDoeuvres().stream()
                        .map(lm -> {
                            BigDecimal brut = BigDecimal.valueOf((long) lm.getNbreHeure() * lm.getTarifHoraire());
                            BigDecimal remise = lm.getTauxRemise() != null ? lm.getTauxRemise() : BigDecimal.ZERO;
                            int net = brut.multiply(BigDecimal.valueOf(100).subtract(remise))
                                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                                    .intValue();
                            return LigneFacturationMainDoeuvreResponse.builder()
                                    .id(lm.getId())
                                    .ligneSourceId(lm.getLigneSourceId())
                                    .dateHeureSaisie(lm.getDateHeureSaisie())
                                    .mainDoeuvreId(lm.getMainDoeuvre() != null ? lm.getMainDoeuvre().getId() : null)
                                    .descriptionMainDoeuvre(lm.getMainDoeuvre() != null
                                            && lm.getMainDoeuvre().getCategorie() != null
                                            ? lm.getMainDoeuvre().getCategorie().getNom()
                                            : null)
                                    .nbreHeure(lm.getNbreHeure())
                                    .tarifHoraire(lm.getTarifHoraire())
                                    .tauxRemise(remise.doubleValue())
                                    .montantTotal(net)
                                    .build();
                        })
                        .toList())
                .build();
    }
}
