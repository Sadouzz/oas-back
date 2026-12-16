package sn.oas.facturation.features.noteDePrix.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix;
import sn.oas.facturation.features.noteDePrix.repository.NoteDePrixRepository;
import sn.oas.facturation.features.pdfGenerator.service.OasBrandedPdfPageEvent;
import sn.oas.facturation.features.pdfGenerator.service.PdfLayout;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Génère le PDF d'une note de prix (facture HT). */
@Service
@RequiredArgsConstructor
public class NoteDePrixPdfService {

    private final NoteDePrixRepository noteDePrixRepository;

    @Transactional(readOnly = true)
    public byte[] generatePdf(Long id, String layoutKey) {
        NoteDePrix n = noteDePrixRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Note de prix introuvable : " + id));
        return render(n, layoutKey);
    }

    static byte[] render(NoteDePrix n, String layoutKey) {
        boolean branded = PdfLayout.AVEC_ENTETE.equals(PdfLayout.normalize(layoutKey));
        Document document = branded
                ? new Document(PageSize.A4, 34, 34, 105, 78)
                : new Document(PageSize.A4, 40, 40, 40, 40);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            if (branded) writer.setPageEvent(new OasBrandedPdfPageEvent());
            document.open();

            Font titreFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Font sousTitre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font texte = FontFactory.getFont(FontFactory.HELVETICA, 10);
            Font header = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);

            Paragraph titre = new Paragraph("NOTE DE PRIX", titreFont);
            titre.setAlignment(Element.ALIGN_CENTER);
            titre.setSpacingAfter(20);
            document.add(titre);

            document.add(new Paragraph("N° : " + valeur(n.getNumero()), sousTitre));
            document.add(new Paragraph("Date : " + valeur(n.getDateCreation()), texte));
            var vehicule = n.getVehicule() != null ? n.getVehicule()
                    : n.getOrdreReparation() != null ? n.getOrdreReparation().getVehicule() : null;
            var client = n.getClient() != null ? n.getClient()
                    : n.getOrdreReparation() != null ? n.getOrdreReparation().getClient() : null;
            if (client != null) {
                document.add(new Paragraph("Client : " + valeur(client.getFirstName()) + " " + valeur(client.getLastName()), texte));
            }
            if (vehicule != null) {
                document.add(new Paragraph("Véhicule : " + valeur(vehicule.getMarque()) + " " + valeur(vehicule.getModele())
                        + " (Immat : " + valeur(vehicule.getImmatriculation()) + ")", texte));
            }
            if (n.getKilometrage() != null) document.add(new Paragraph("Kilométrage : " + n.getKilometrage(), texte));
            if (n.getRemarque() != null) document.add(new Paragraph("Remarque : " + n.getRemarque(), texte));
            document.add(new Paragraph(" "));

            if (n.getLignesFacturationPieces() != null && !n.getLignesFacturationPieces().isEmpty()) {
                document.add(new Paragraph("Pièces :", sousTitre));
                document.add(new Paragraph(" "));
                PdfPTable table = table(header, "Désignation", "Quantité", "Prix unitaire", "Remise (%)", "Total net");
                for (LigneFacturationPiece l : n.getLignesFacturationPieces()) {
                    BigDecimal brut = BigDecimal.valueOf((long) nz(l.getQuantite()) * nz(l.getPrix()));
                    String designation = l.getPiece() != null ? l.getPiece().getDesignation() : l.getDesignationPds();
                    ligne(table, texte, valeur(designation), String.valueOf(nz(l.getQuantite())), String.valueOf(nz(l.getPrix())),
                            valeur(l.getTauxRemise() == null ? BigDecimal.ZERO : l.getTauxRemise()), net(brut, l.getTauxRemise()));
                }
                document.add(table);
                document.add(new Paragraph(" "));
            }

            if (n.getLignesFacturationMainDoeuvres() != null && !n.getLignesFacturationMainDoeuvres().isEmpty()) {
                document.add(new Paragraph("Main d'œuvre :", sousTitre));
                document.add(new Paragraph(" "));
                PdfPTable table = table(header, "Prestation", "Heures", "Tarif horaire", "Remise (%)", "Total net");
                for (LigneFacturationMainDoeuvre l : n.getLignesFacturationMainDoeuvres()) {
                    BigDecimal brut = BigDecimal.valueOf((long) nz(l.getNbreHeure()) * nz(l.getTarifHoraire()));
                    String designation = l.getMainDoeuvre() == null ? "" : valeur(l.getMainDoeuvre().getDescription());
                    ligne(table, texte, designation, String.valueOf(l.getNbreHeure()), String.valueOf(l.getTarifHoraire()),
                            valeur(l.getTauxRemise() == null ? BigDecimal.ZERO : l.getTauxRemise()), net(brut, l.getTauxRemise()));
                }
                document.add(table);
                document.add(new Paragraph(" "));
            }

            document.add(new Paragraph("Montant HT : " + valeur(n.getMontantHT()), sousTitre));
            if (n.getMontantAutre() != null && n.getMontantAutre().signum() > 0) {
                document.add(new Paragraph("Autre : " + n.getMontantAutre(), texte));
            }
            document.add(new Paragraph("Montant payé : " + valeur(n.getMontantPaye()), texte));
            document.add(new Paragraph("Reste à payer : " + valeur(n.getResteAPayer()), texte));
            Paragraph total = new Paragraph("Montant total : " + valeur(n.getMontantTotal()), titreFont);
            total.setSpacingBefore(10);
            total.setAlignment(Element.ALIGN_RIGHT);
            document.add(total);
        } catch (Exception e) {
            throw new RuntimeException("Erreur lors de la génération du PDF de la note de prix", e);
        } finally {
            if (document.isOpen()) document.close();
        }
        return baos.toByteArray();
    }

    private static PdfPTable table(Font header, String... titres) throws Exception {
        PdfPTable table = new PdfPTable(titres.length);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{4f, 1.2f, 1.8f, 1.5f, 2f});
        for (String t : titres) {
            PdfPCell cell = new PdfPCell(new Phrase(t, header));
            cell.setBackgroundColor(Color.DARK_GRAY);
            cell.setPadding(5);
            table.addCell(cell);
        }
        return table;
    }

    private static void ligne(PdfPTable table, Font font, String... valeurs) {
        for (String v : valeurs) table.addCell(new Phrase(v, font));
    }

    private static String net(BigDecimal brut, BigDecimal taux) {
        BigDecimal t = taux == null ? BigDecimal.ZERO : taux;
        return brut.subtract(brut.multiply(t).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP))
                .stripTrailingZeros().toPlainString();
    }

    private static int nz(Integer v) { return v == null ? 0 : v; }

    private static String valeur(Object v) { return v == null ? "" : String.valueOf(v); }
}
