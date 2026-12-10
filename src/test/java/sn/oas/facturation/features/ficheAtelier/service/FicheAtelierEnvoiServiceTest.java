package sn.oas.facturation.features.ficheAtelier.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.ficheAtelier.data.entity.FicheAtelier;
import sn.oas.facturation.features.ficheAtelier.repository.FicheAtelierRepository;
import sn.oas.facturation.features.notification.service.EmailService;
import sn.oas.facturation.features.notification.service.ClientEmailTemplateService;
import sn.oas.facturation.features.notification.service.EmailAttachment;

import java.util.Optional;
import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FicheAtelierEnvoiServiceTest {
    @Mock FicheAtelierRepository repository;
    @Mock FicheAtelierPdfService pdfService;
    @Mock EmailService emailService;
    @Mock ClientEmailTemplateService clientEmailTemplateService;
    @InjectMocks FicheAtelierEnvoiService service;

    @Test
    void emailContientLePdfSigne() {
        FicheAtelier fiche = FicheAtelier.builder().id(7L).numero("FA-7")
                .client(Client.builder().email("client@example.test").build()).build();
        byte[] pdf = "%PDF-fiche".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        byte[] conditions = "%PDF-conditions".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        when(repository.findById(7L)).thenReturn(Optional.of(fiche));
        when(pdfService.genererFicheEmail(7L)).thenReturn(pdf);
        when(pdfService.genererConditionsEmail(7L)).thenReturn(conditions);
        when(clientEmailTemplateService.ficheAtelier(null, "FA-7", "—")).thenReturn("<html>fiche</html>");

        service.envoyerApresCreation(new FicheAtelierCreee(7L));

        verify(emailService).sendHtmlEmailWithAttachments(eq("client@example.test"),
                contains("FA-7"), eq("<html>fiche</html>"), argThat(attachments ->
                        attachments.size() == 2
                                && attachments.get(0).name().equals("Fiche-Atelier-FA-7.pdf")
                                && attachments.get(0).data() == pdf
                                && attachments.get(1).name().equals("Conditions-generales-FA-7.pdf")
                                && attachments.get(1).data() == conditions));
    }

    @Test
    void absenceEmailNeProvoquePasUnEnvoi() {
        FicheAtelier fiche = FicheAtelier.builder().id(7L).numero("FA-7")
                .client(Client.builder().build()).build();
        when(repository.findById(7L)).thenReturn(Optional.of(fiche));

        service.envoyerApresCreation(new FicheAtelierCreee(7L));

        verifyNoInteractions(pdfService, emailService);
    }
}
