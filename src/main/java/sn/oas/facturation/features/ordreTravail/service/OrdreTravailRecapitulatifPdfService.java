package sn.oas.facturation.features.ordreTravail.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.oas.facturation.features.ordreReparation.dto.responses.AdditionalStubs;
import sn.oas.facturation.features.ordreReparation.dto.responses.ProformaSummaryDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepDiagnosticResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepReceptionResponseDto;
import sn.oas.facturation.features.ordreReparation.service.OrdreReparationService;
import sn.oas.facturation.features.ordreTravail.dto.responses.StepRecapitulatifResponseDto;
import sn.oas.facturation.features.pdfGenerator.service.HtmlToPdfService;
import sn.oas.facturation.features.pdfGenerator.service.PdfLayout;
import sn.oas.facturation.shared.exception.BadRequestException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OrdreTravailRecapitulatifPdfService {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private final OrdreTravailService ordreTravailService;
    private final OrdreReparationService ordreReparationService;
    private final HtmlToPdfService pdfService;

    @Transactional(readOnly = true)
    public byte[] generer(Long id, String layoutKey, String prixMode) {
        String layout = PdfLayout.normalize(layoutKey);
        String mode = prixMode == null ? "SANS_PRIX" : prixMode.trim().toUpperCase(Locale.ROOT);
        if (!List.of("SANS_PRIX", "AVEC_PRIX").contains(mode)) {
            throw new BadRequestException("Mode de prix PDF invalide.");
        }
        boolean avecPrix = "AVEC_PRIX".equals(mode);
        StepRecapitulatifResponseDto ot = ordreTravailService.getStepRecapitulatif(id);
        StepReceptionResponseDto reception = ot.getOrdreReparationId() == null ? null
                : ordreReparationService.getStepReception(ot.getOrdreReparationId());
        StepDiagnosticResponseDto diagnostic = ot.getOrdreReparationId() == null ? null
                : ordreReparationService.getStepDiagnostic(ot.getOrdreReparationId());
        var techniciens = ordreTravailService.getStepAssignation(id).getTechniciens();
        ProformaSummaryDto proforma = ot.getProforma();

        String clientNom = ot.getClient() == null ? "" :
                safe(ot.getClient().getFirstName()) + " " + safe(ot.getClient().getLastName());
        String immatriculation = ot.getVehicule() == null ? "" : safe(ot.getVehicule().getImmatriculation());
        Map<String, String> tokens = Map.of(
                "numero", safe(ot.getNumero()),
                "clientNom", clientNom.trim(),
                "immatriculation", immatriculation,
                "ordreReparationNumero", safe(ot.getOrdreReparationNumero()),
                "proformaNumero", proforma == null ? "" : safe(proforma.getNumero()));

        StringBuilder body = new StringBuilder();
        body.append("<h1>Fiche récapitulative de l'ordre de travail</h1>");
        body.append("<p class='meta'>OT ").append(escape(ot.getNumero())).append(" · Émis le ")
                .append(escape(LocalDateTime.now().format(DATE))).append("</p>");
        body.append("<table class='identite'>");
        row(body, "Ordre de réparation", ot.getOrdreReparationNumero());
        row(body, "Proforma accepté", proforma == null ? null : proforma.getNumero());
        row(body, "Client", clientNom.trim());
        if (ot.getClient() != null) row(body, "Téléphone", ot.getClient().getPhone());
        row(body, "Véhicule", ot.getVehicule() == null ? null :
                immatriculation + " · " + safe(ot.getVehicule().getMarque()) + " " + safe(ot.getVehicule().getModele()));
        if (ot.getVehicule() != null && ot.getVehicule().getKilometrage() != null) {
            row(body, "Kilométrage", ot.getVehicule().getKilometrage() + " km");
        }
        body.append("</table>");

        if (reception != null) {
            body.append("<h2>Travaux demandés</h2>");
            if (reception.getLignesTravaux() != null && !reception.getLignesTravaux().isEmpty()) {
                body.append("<ul>");
                reception.getLignesTravaux().forEach(ligne -> body.append("<li>").append(escape(ligne.getNom())).append("</li>"));
                body.append("</ul>");
            } else paragraph(body, reception.getDescriptionTravaux());
            if (reception.getLignesDefauts() != null && !reception.getLignesDefauts().isEmpty()) {
                body.append("<h2>Défauts constatés</h2><table><tr><th>Élément</th><th>Constat</th></tr>");
                reception.getLignesDefauts().stream().filter(ligne -> !Boolean.TRUE.equals(ligne.getArchive()))
                        .forEach(ligne -> body.append("<tr><td>").append(escape(ligne.getNom()))
                                .append("</td><td>").append(escape(ligne.getDesignation())).append("</td></tr>"));
                body.append("</table>");
            }
        }
        if (diagnostic != null && diagnostic.getDiagnostic() != null) {
            var details = diagnostic.getDiagnostic();
            body.append("<h2>Diagnostic atelier</h2>");
            labeledParagraph(body, "Pannes détectées", details.getPannesDetectees());
            labeledParagraph(body, "Observations", details.getObservations());
            labeledParagraph(body, "Recommandations", details.getRecommandations());
            if (details.getRemarques() != null) {
                details.getRemarques().forEach(remarque -> labeledParagraph(body,
                        remarque.getTechnicienNom(), remarque.getContenu() == null ? remarque.getTexte() : remarque.getContenu()));
            }
        }
        if (techniciens != null && !techniciens.isEmpty()) {
            body.append("<h2>Techniciens affectés</h2><p>");
            for (int i = 0; i < techniciens.size(); i++) {
                if (i > 0) body.append(" · ");
                body.append(escape(safe(techniciens.get(i).getPrenom()) + " " + safe(techniciens.get(i).getNom())));
            }
            body.append("</p>");
        }
        if (proforma != null) {
            if (proforma.getLignesPieces() != null && !proforma.getLignesPieces().isEmpty()) {
                body.append("<h2>Pièces et fournitures prévues</h2><table><tr><th>Désignation</th><th>Qté</th>");
                if (avecPrix) body.append("<th>Total HT</th>");
                body.append("</tr>");
                for (AdditionalStubs.LigneProformaPieceDto ligne : proforma.getLignesPieces()) {
                    body.append("<tr><td>").append(escape(ligne.getNom())).append("</td><td>")
                            .append(ligne.getQuantite() == null ? "" : ligne.getQuantite()).append("</td>");
                    if (avecPrix) body.append("<td>").append(montant(ligne.getMontantTotal())).append(" FCFA</td>");
                    body.append("</tr>");
                }
                body.append("</table>");
            }
            if (proforma.getLignesMainDoeuvres() != null && !proforma.getLignesMainDoeuvres().isEmpty()) {
                body.append("<h2>Main-d'œuvre prévue</h2><table><tr><th>Prestation</th><th>Heures</th>");
                if (avecPrix) body.append("<th>Total HT</th>");
                body.append("</tr>");
                for (AdditionalStubs.LigneProformaMoDto ligne : proforma.getLignesMainDoeuvres()) {
                    body.append("<tr><td>").append(escape(ligne.getNom())).append("</td><td>")
                            .append(ligne.getNbreHeure() == null ? "" : ligne.getNbreHeure()).append("</td>");
                    if (avecPrix) body.append("<td>").append(montant(ligne.getMontantTotal())).append(" FCFA</td>");
                    body.append("</tr>");
                }
                body.append("</table>");
            }
            if (avecPrix) {
                body.append("<h2>Récapitulatif financier</h2><table>");
                row(body, "Montant HT", montant(proforma.getMontantHT()) + " FCFA");
                row(body, "TVA", montant(proforma.getMontantTVA()) + " FCFA");
                row(body, "Total TTC", montant(proforma.getMontantTTC()) + " FCFA");
                body.append("</table>");
            }
        }
        if (ot.getPiecesManquantesProforma() != null && !ot.getPiecesManquantesProforma().isEmpty()) {
            body.append("<h2>Pièces à approvisionner</h2><table><tr><th>Désignation</th><th>Quantité manquante</th></tr>");
            ot.getPiecesManquantesProforma().forEach(piece -> body.append("<tr><td>")
                    .append(escape(piece.getDesignation())).append("</td><td>")
                    .append(piece.getQuantiteManquante() == null ? "" : piece.getQuantiteManquante())
                    .append("</td></tr>"));
            body.append("</table>");
        }

        byte[] configured = pdfService.genererTemplatePdfSiConfigure("ORDRE_TRAVAIL", layout, tokens, body.toString());
        if (configured != null) return configured;
        String html = """
                <html><head><meta charset="UTF-8"/><style>
                @page{size:A4 portrait;margin:12mm 14mm}body{font-family:Arial,sans-serif;font-size:9pt;line-height:1.35;color:#1c2b39}
                h1{font-size:17pt;color:#12304a;margin:0 0 5pt}h2{font-size:11pt;color:#12304a;margin:13pt 0 5pt}
                p{margin:4pt 0;white-space:pre-wrap}.meta{color:#526374;margin-bottom:13pt}
                table{width:100%;border-collapse:collapse;margin:6pt 0 10pt;page-break-inside:auto}
                tr{page-break-inside:avoid}th,td{border:1px solid #abb7c2;padding:5pt 6pt;text-align:left;vertical-align:top}
                th{background:#edf2f6;color:#12304a} .identite th{width:34%}
                ul{margin:4pt 0 10pt;padding-left:16pt}li{margin-bottom:2pt}
                </style></head><body>
                """ + body + "</body></html>";
        return pdfService.genererHtmlEnPdfAvecPresentation(html, layout);
    }

    private static void row(StringBuilder html, String label, String value) {
        html.append("<tr><th>").append(escape(label)).append("</th><td>").append(escape(value)).append("</td></tr>");
    }

    private static void labeledParagraph(StringBuilder html, String label, String value) {
        if (value != null && !value.isBlank()) {
            html.append("<p><b>").append(escape(label)).append(" :</b> ")
                    .append(escape(value).replace("\n", "<br/>")) .append("</p>");
        }
    }

    private static void paragraph(StringBuilder html, String value) {
        if (value != null && !value.isBlank()) html.append("<p>").append(escape(value).replace("\n", "<br/>")) .append("</p>");
    }

    private static String montant(Double value) { return value == null ? "0" : String.format(Locale.FRANCE, "%,.0f", value); }
    private static String safe(String value) { return value == null ? "" : value; }
    private static String escape(String value) {
        return safe(value).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
