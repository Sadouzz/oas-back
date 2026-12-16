package sn.oas.facturation.features.noteDePrix.service;

import com.lowagie.text.Document;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix;
import sn.oas.facturation.features.pdfGenerator.service.OasBrandedPdfPageEvent;
import sn.oas.facturation.features.pdfGenerator.service.PdfLayout;

import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;

final class NoteDePrixPdf {
    private NoteDePrixPdf() {}

    static byte[] generer(NoteDePrix note, String layoutKey) {
        boolean avecEntete = PdfLayout.AVEC_ENTETE.equals(PdfLayout.normalize(layoutKey));
        Document document = new Document(PageSize.A4, 40, 40, avecEntete ? 105 : 40, avecEntete ? 78 : 40);
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        try {
            PdfWriter writer = PdfWriter.getInstance(document, sortie);
            if (avecEntete) writer.setPageEvent(new OasBrandedPdfPageEvent());
            document.open();
            document.add(new Paragraph("Note de prix " + note.getNumero()));
            if (note.getDateCreation() != null) {
                document.add(new Paragraph(note.getDateCreation().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))));
            }
            if (note.getClient() != null) {
                document.add(new Paragraph("Client : " + note.getClient().getFirstName()
                        + " " + note.getClient().getLastName()));
            }
            var tableau = new com.lowagie.text.pdf.PdfPTable(new float[]{5, 1, 2, 1});
            tableau.setWidthPercentage(100);
            tableau.setSpacingBefore(16);
            for (String titre : new String[]{"Désignation", "Qté / h", "Prix unitaire", "Remise %"}) {
                tableau.addCell(titre);
            }
            tableau.setHeaderRows(1);
            for (var ligne : note.getLignesFacturationPieces()) {
                tableau.addCell(ligne.getPiece() == null ? texte(ligne.getDesignationPds()) : texte(ligne.getPiece().getDesignation()));
                tableau.addCell(texte(ligne.getQuantite()));
                tableau.addCell(texte(ligne.getPrix()));
                tableau.addCell(texte(ligne.getTauxRemise()));
            }
            for (var ligne : note.getLignesFacturationMainDoeuvres()) {
                tableau.addCell(ligne.getMainDoeuvre() == null ? "Main-d’œuvre" : texte(ligne.getMainDoeuvre().getDescription()));
                tableau.addCell(texte(ligne.getNbreHeure()));
                tableau.addCell(texte(ligne.getTarifHoraire()));
                tableau.addCell(texte(ligne.getTauxRemise()));
            }
            if (tableau.size() > 1) document.add(tableau);
            document.add(new Paragraph("Montant total : " + note.getMontantTotal() + " F CFA"));
            if (note.getMontantPaye() != null) {
                document.add(new Paragraph("Montant payé : " + note.getMontantPaye() + " F CFA"));
            }
            if (note.getResteAPayer() != null) {
                document.add(new Paragraph("Reste à payer : " + note.getResteAPayer() + " F CFA"));
            }
            document.close();
            return sortie.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de générer le PDF de la note de prix.", e);
        }
    }
    private static String texte(Object valeur) {
        return valeur == null ? "" : valeur.toString();
    }
}
