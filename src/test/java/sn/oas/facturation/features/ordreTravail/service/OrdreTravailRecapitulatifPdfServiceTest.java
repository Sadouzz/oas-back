package sn.oas.facturation.features.ordreTravail.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sn.oas.facturation.features.ordreReparation.dto.responses.AdditionalStubs;
import sn.oas.facturation.features.ordreReparation.dto.responses.ProformaSummaryDto;
import sn.oas.facturation.features.ordreReparation.service.OrdreReparationService;
import sn.oas.facturation.features.ordreTravail.dto.responses.StepAssignationResponseDto;
import sn.oas.facturation.features.ordreTravail.dto.responses.StepRecapitulatifResponseDto;
import sn.oas.facturation.features.pdfGenerator.service.HtmlToPdfService;
import sn.oas.facturation.features.pdfTemplate.service.PdfTemplateService;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrdreTravailRecapitulatifPdfServiceTest {
    @Mock OrdreTravailService ordreTravailService;
    @Mock OrdreReparationService ordreReparationService;
    @Mock HtmlToPdfService pdfService;
    @InjectMocks OrdreTravailRecapitulatifPdfService service;

    @Test
    void ficheAtelierSansPrixContientLesLignesMaisAucunMontant() {
        StepRecapitulatifResponseDto ot = new StepRecapitulatifResponseDto();
        ot.setNumero("OT-7");
        ProformaSummaryDto proforma = new ProformaSummaryDto();
        proforma.setNumero("PF-7");
        proforma.setMontantHT(45000.0);
        AdditionalStubs.LigneProformaPieceDto piece = new AdditionalStubs.LigneProformaPieceDto();
        piece.setNom("Filtre <huile>");
        piece.setQuantite(2);
        piece.setMontantTotal(45000.0);
        proforma.setLignesPieces(List.of(piece));
        ot.setProforma(proforma);
        when(ordreTravailService.getStepRecapitulatif(7L)).thenReturn(ot);
        when(ordreTravailService.getStepAssignation(7L)).thenReturn(new StepAssignationResponseDto());
        when(pdfService.genererHtmlEnPdfAvecPresentation(anyString(), eq("AVEC_ENTETE"))).thenReturn(new byte[] { 1 });

        assertArrayEquals(new byte[] { 1 }, service.generer(7L, "AVEC_ENTETE", "SANS_PRIX"));

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(pdfService).genererHtmlEnPdfAvecPresentation(html.capture(), eq("AVEC_ENTETE"));
        assertTrue(html.getValue().contains("Filtre &lt;huile&gt;"));
        assertFalse(html.getValue().contains("FCFA"));
        assertFalse(html.getValue().contains("Récapitulatif financier"));
    }

    @Test
    void ficheChiffreeMontreLesTotauxEtRespecteLaPresentationSansEntete() {
        StepRecapitulatifResponseDto ot = new StepRecapitulatifResponseDto();
        ot.setNumero("OT-8");
        ProformaSummaryDto proforma = new ProformaSummaryDto();
        proforma.setMontantHT(45000.0);
        proforma.setMontantTVA(8100.0);
        proforma.setMontantTTC(53100.0);
        ot.setProforma(proforma);
        when(ordreTravailService.getStepRecapitulatif(8L)).thenReturn(ot);
        when(ordreTravailService.getStepAssignation(8L)).thenReturn(new StepAssignationResponseDto());
        when(pdfService.genererHtmlEnPdfAvecPresentation(anyString(), eq("SANS_ENTETE"))).thenReturn(new byte[] { 2 });

        assertArrayEquals(new byte[] { 2 }, service.generer(8L, "SANS_ENTETE", "AVEC_PRIX"));

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(pdfService).genererHtmlEnPdfAvecPresentation(html.capture(), eq("SANS_ENTETE"));
        assertTrue(html.getValue().contains("Récapitulatif financier"));
        assertTrue(html.getValue().contains("53"));
        assertTrue(html.getValue().contains("FCFA"));
    }

    @Test
    void genereUnPdfLisibleAvecLaPresentationOas() {
        StepRecapitulatifResponseDto ot = new StepRecapitulatifResponseDto();
        ot.setNumero("OT-9");
        when(ordreTravailService.getStepRecapitulatif(9L)).thenReturn(ot);
        when(ordreTravailService.getStepAssignation(9L)).thenReturn(new StepAssignationResponseDto());
        HtmlToPdfService renderer = new HtmlToPdfService(mock(PdfTemplateService.class));
        OrdreTravailRecapitulatifPdfService realService = new OrdreTravailRecapitulatifPdfService(
                ordreTravailService, ordreReparationService, renderer);

        byte[] pdf = realService.generer(9L, "AVEC_ENTETE", "SANS_PRIX");

        assertTrue(pdf.length > 1000);
        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
    }
}
