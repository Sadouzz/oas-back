package sn.oas.facturation.features.notification.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sn.oas.facturation.features.notification.data.entity.ClientEmailTemplateConfig;
import sn.oas.facturation.features.notification.repository.ClientEmailTemplateConfigRepository;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientEmailTemplateServiceTest {

    @Mock
    ClientEmailTemplateConfigRepository repository;

    @Test
    void utiliseTextePersonnaliseEnBaseAvecPlaceholdersEtFallbackParDefaut() {
        ClientEmailTemplateService service = new ClientEmailTemplateService(repository);

        when(repository.findById(ClientEmailTemplateDefaults.CODE_VEHICULE_RESTITUE))
                .thenReturn(Optional.of(ClientEmailTemplateConfig.builder()
                        .code(ClientEmailTemplateDefaults.CODE_VEHICULE_RESTITUE)
                        .libelle("Restitution")
                        .eyebrow("RESTITUTION")
                        .title("Merci {prenom}")
                        .intro("Dossier {numero} pour {immatriculation}.")
                        .sectionTitle("Garantie atelier")
                        .sectionBody("Garantie de {garantieMois} mois uniquement sur {immatriculation}.")
                        .footerNote("Document joint : {document}.")
                        .build()));

        String html = service.vehiculeRestitue("Ousman", "DK-OR-1", "DK-1234-AA", 6, "facture");

        assertTrue(html.contains("Merci Ousman"));
        assertTrue(html.contains("Dossier DK-OR-1 pour DK-1234-AA."));
        assertTrue(html.contains("Garantie de 6 mois uniquement sur DK-1234-AA."));
        assertTrue(html.contains("Document joint : facture."));

        // Fallback sans repository (ou si non trouvé en base)
        ClientEmailTemplateService fallbackService = new ClientEmailTemplateService();
        String defaultHtml = fallbackService.vehiculeRestitue("Ousman", "DK-OR-1", "DK-1234-AA", 3, null);
        assertTrue(defaultHtml.contains("3 mois de garantie"));
        assertTrue(defaultHtml.contains("Conservez ce message avec vos documents d’entretien."));
    }

    @Test
    void utiliseNoticeTimbreHtPersonnaliseeEtFallbackParDefaut() {
        ClientEmailTemplateService service = new ClientEmailTemplateService(repository);

        when(repository.findById(ClientEmailTemplateDefaults.CODE_PROFORMA_NOTICE_REGIME_HT))
                .thenReturn(Optional.of(ClientEmailTemplateConfig.builder()
                        .code(ClientEmailTemplateDefaults.CODE_PROFORMA_NOTICE_REGIME_HT)
                        .sectionBody("Timbre spécial HT de {rate} % appliqué.")
                        .build()));

        String custom = service.renderSectionText(
                ClientEmailTemplateDefaults.CODE_PROFORMA_NOTICE_REGIME_HT,
                Map.of("rate", "1"));
        assertEquals("Timbre spécial HT de 1 % appliqué.", custom);

        ClientEmailTemplateService fallbackService = new ClientEmailTemplateService();
        String def = fallbackService.renderSectionText(
                ClientEmailTemplateDefaults.CODE_PROFORMA_NOTICE_REGIME_HT,
                Map.of("rate", "1"));
        assertTrue(def.contains("en HT"));
        assertTrue(def.contains("1 %"));
    }

    @Test
    void emailProformaAvecDecisionGardeLesActionsEtLaNoticeFiscale() {
        String html = new ClientEmailTemplateService().proformaAvecDecision(
                "Awa", "PF-7", "https://oas-senegal.com/accepter?token=abc",
                "https://oas-senegal.com/refuser?token=def", "Information sur le timbre fiscal.");

        assertTrue(html.contains("Accepter le proforma"));
        assertTrue(html.contains("Refuser le proforma"));
        assertTrue(html.contains("https://oas-senegal.com/accepter?token=abc"));
        assertTrue(html.contains("https://oas-senegal.com/refuser?token=def"));
        assertTrue(html.contains("Information sur le timbre fiscal."));
    }
}
