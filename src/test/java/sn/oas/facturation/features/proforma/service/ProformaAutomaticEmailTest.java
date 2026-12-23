package sn.oas.facturation.features.proforma.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.notification.service.ClientEmailTemplateService;
import sn.oas.facturation.features.notification.service.MailDeliveryAsyncService;
import sn.oas.facturation.features.notification.service.NotificationService;
import sn.oas.facturation.features.pdfGenerator.service.ProformaGenerator;
import sn.oas.facturation.features.proforma.data.entity.Proforma;
import sn.oas.facturation.features.proforma.repository.ProformaRepository;
import sn.oas.facturation.security.JwtUtil;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProformaAutomaticEmailTest {
    @Mock ProformaRepository proformaRepository;
    @Mock NotificationService notificationService;
    @Mock MailDeliveryAsyncService mailDeliveryAsyncService;
    @Mock ClientEmailTemplateService clientEmailTemplateService;
    @Mock ProformaGenerator proformaGenerator;
    @Mock JwtUtil jwtUtil;
    @InjectMocks ProformaServiceImpl service;

    @Test
    void premierEnvoiAutomatiqueContientLesDeuxDecisionsEtLePdf() {
        ReflectionTestUtils.setField(service, "frontendUrl", "http://localhost:4200");
        Client client = Client.builder().id(3L).firstName("Awa")
                .email("awa@example.com").build();
        Proforma proforma = Proforma.builder().id(7L).numero("PF-7").client(client)
                .visibleClient(false).timbreFiscalRate(BigDecimal.ONE)
                .montantTVA(BigDecimal.ZERO).montantTimbre(BigDecimal.ZERO).build();
        when(proformaRepository.findByIdForFactureConversion(7L)).thenReturn(Optional.of(proforma));
        when(proformaRepository.save(any(Proforma.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(proformaGenerator.genererProformaPdf(proforma, "AVEC_ENTETE")).thenReturn(new byte[] { 1, 2, 3 });
        when(jwtUtil.generateProformaEmailActionToken(eq(7L), eq(3L), eq("awa@example.com"), eq("ACCEPTER"), anyLong()))
                .thenReturn("accept-token");
        when(jwtUtil.generateProformaEmailActionToken(eq(7L), eq(3L), eq("awa@example.com"), eq("REFUSER"), anyLong()))
                .thenReturn("reject-token");
        when(clientEmailTemplateService.proformaAvecDecision(eq("Awa"), eq("PF-7"),
                eq("http://localhost:4200/proforma-decision?token=accept-token"),
                eq("http://localhost:4200/proforma-decision?token=reject-token"), contains("timbre")))
                .thenReturn("email avec décisions");

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.validerEnvoi(7L);
            assertTrue(proforma.getVisibleClient());
            assertNotNull(proforma.getEmailDecisionTokenIssuedAtMillis());
            verifyNoInteractions(mailDeliveryAsyncService);
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verify(mailDeliveryAsyncService).sendEmailWithPdfAttachmentAsync(
                eq("awa@example.com"), contains("PF-7"), eq("email avec décisions"),
                eq("proforma_PF-7.pdf"), any(), eq(true));
    }
}
