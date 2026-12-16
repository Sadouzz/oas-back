package sn.oas.facturation.features.ficheAtelier.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.ficheAtelier.data.entity.FicheAtelier;
import sn.oas.facturation.features.ficheAtelier.data.entity.FicheAtelierPdf;
import sn.oas.facturation.features.ficheAtelier.repository.FicheAtelierPdfRepository;
import sn.oas.facturation.features.ficheAtelier.repository.FicheAtelierRepository;
import sn.oas.facturation.features.notification.service.ClientEmailTemplateService;
import sn.oas.facturation.features.notification.service.EmailService;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FicheAtelierEnvoiServiceTest {
    @Mock FicheAtelierRepository repository;
    @Mock FicheAtelierPdfRepository pdfRepository;
    @Mock FicheAtelierPdfService pdfService;
    @Mock EmailService emailService;
    @Mock ClientEmailTemplateService clientEmailTemplateService;
    @InjectMocks FicheAtelierEnvoiService service;

    private static final byte[] PDF = "%PDF".getBytes(StandardCharsets.US_ASCII);

    @Test
    void figeLePdfPuisEnvoieLEmail() {
        FicheAtelier fiche = FicheAtelier.builder().id(7L).numero("FA-7")
                .client(Client.builder().firstName("Awa").email("client@example.test").build()).build();
        byte[] pdf = "%PDF-fiche".getBytes(StandardCharsets.US_ASCII);
        byte[] conditions = "%PDF-conditions".getBytes(StandardCharsets.US_ASCII);
        when(repository.findById(7L)).thenReturn(Optional.of(fiche));
        when(pdfRepository.existsById(7L)).thenReturn(false);
        when(pdfService.generer(7L)).thenReturn(PDF);
        when(pdfService.genererFicheEmail(7L)).thenReturn(pdf);
        when(pdfService.genererConditionsEmail(7L)).thenReturn(conditions);
        when(clientEmailTemplateService.ficheAtelier("Awa", "FA-7", "—")).thenReturn("<html>fiche</html>");

        service.apresCreation(new FicheAtelierCreee(7L));

        verify(pdfRepository).save(any(FicheAtelierPdf.class));
        verify(emailService).sendHtmlEmailWithAttachments(eq("client@example.test"),
                contains("FA-7"), eq("<html>fiche</html>"), argThat(attachments ->
                        attachments.size() == 2
                                && attachments.get(0).name().equals("Fiche-Atelier-FA-7.pdf")
                                && attachments.get(0).data() == pdf
                                && attachments.get(1).name().equals("Conditions-generales-FA-7.pdf")
                                && attachments.get(1).data() == conditions));
    }

    @Test
    void neRegenerePasUnPdfDejaFigeEtNEnvoieRienSansEmail() {
        FicheAtelier fiche = FicheAtelier.builder().id(7L).numero("FA-7")
                .client(Client.builder().build()).build();
        when(repository.findById(7L)).thenReturn(Optional.of(fiche));
        when(pdfRepository.existsById(7L)).thenReturn(true);

        service.apresCreation(new FicheAtelierCreee(7L));

        verify(pdfRepository, never()).save(any());
        verifyNoInteractions(pdfService, emailService);
    }

    @Test
    void unEchecDuPdfFigeNEmpechePasLEmail() {
        FicheAtelier fiche = FicheAtelier.builder().id(7L).numero("FA-7")
                .client(Client.builder().firstName("Awa").email("client@example.test").build()).build();
        when(repository.findById(7L)).thenReturn(Optional.of(fiche));
        when(pdfRepository.existsById(7L)).thenReturn(false);
        when(pdfService.generer(7L)).thenThrow(new IllegalStateException("boom"));
        when(pdfService.genererFicheEmail(7L)).thenReturn(PDF);
        when(pdfService.genererConditionsEmail(7L)).thenReturn(PDF);
        when(clientEmailTemplateService.ficheAtelier(any(), any(), any())).thenReturn("<p>ok</p>");

        service.apresCreation(new FicheAtelierCreee(7L));

        verify(emailService).sendHtmlEmailWithAttachments(anyString(), anyString(), anyString(), anyList());
    }
}
