package sn.oas.facturation.features.importExcel;

import java.util.List;

/** Rapport d'un import Excel : chaque ligne est créée ou rejetée avec son motif. */
public record ImportResultDto(
        String type,
        int totalLignes,
        int crees,
        int rejetees,
        List<LigneErreur> erreurs
) {
    /** {@code ligne} est le numéro de ligne Excel (la ligne d'en-tête est la ligne 1). */
    public record LigneErreur(int ligne, String message) {
    }
}
