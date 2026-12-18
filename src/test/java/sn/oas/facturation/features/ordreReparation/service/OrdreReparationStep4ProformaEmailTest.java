package sn.oas.facturation.features.ordreReparation.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import sn.oas.facturation.features.diagnostic.data.entity.Diagnostic;
import sn.oas.facturation.features.diagnostic.data.enums.StatutDiagnostic;
import sn.oas.facturation.features.ordreReparation.data.entity.OrdreReparation;
import sn.oas.facturation.features.ordreReparation.data.enums.StatutOrdreReparation;
import sn.oas.facturation.features.ordreReparation.repository.OrdreReparationRepository;
import sn.oas.facturation.features.ordreTravail.repository.OrdreTravailRepository;
import sn.oas.facturation.features.proforma.data.entity.Proforma;
import sn.oas.facturation.features.proforma.repository.ProformaRepository;
import sn.oas.facturation.features.proforma.service.ProformaService;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrdreReparationStep4ProformaEmailTest {

    @Mock OrdreReparationRepository ordreReparationRepository;
    @Mock OrdreTravailRepository ordreTravailRepository;
    @Mock ProformaRepository proformaRepository;
    @Mock ProformaService proformaService;

    @InjectMocks OrdreReparationServiceImpl service;

    @Test
    void passageStep4ProformaEnvoieAutomatiquementLeProformaNonEncorePublie() {
        ReflectionTestUtils.setField(service, "proformaService", proformaService);

        OrdreReparation ordre = OrdreReparation.builder()
                .id(10L)
                .numero("DK-OR-10")
                .statut(StatutOrdreReparation.PIECES_MO)
                .diagnostic(Diagnostic.builder().statut(StatutDiagnostic.TERMINE).build())
                .build();
        Proforma proforma = Proforma.builder().id(55L).numero("DK-PF-55").visibleClient(false).build();

        when(ordreReparationRepository.findByIdForFacturation(10L)).thenReturn(Optional.of(ordre));
        when(ordreTravailRepository.existsByOrdreReparationId(10L)).thenReturn(false);
        when(ordreReparationRepository.save(any(OrdreReparation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(proformaRepository.findByOrdreReparationId(10L)).thenReturn(Optional.of(proforma));

        service.updateStatut(10L, "PROFORMA");

        verify(proformaService).validerEnvoi(55L);
    }

    @Test
    void passageStep4ProformaNeRenvoiePasSiDejaVisibleClient() {
        ReflectionTestUtils.setField(service, "proformaService", proformaService);

        OrdreReparation ordre = OrdreReparation.builder()
                .id(10L)
                .numero("DK-OR-10")
                .statut(StatutOrdreReparation.PIECES_MO)
                .diagnostic(Diagnostic.builder().statut(StatutDiagnostic.TERMINE).build())
                .build();
        Proforma proforma = Proforma.builder().id(55L).numero("DK-PF-55").visibleClient(true).build();

        when(ordreReparationRepository.findByIdForFacturation(10L)).thenReturn(Optional.of(ordre));
        when(ordreTravailRepository.existsByOrdreReparationId(10L)).thenReturn(false);
        when(ordreReparationRepository.save(any(OrdreReparation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(proformaRepository.findByOrdreReparationId(10L)).thenReturn(Optional.of(proforma));

        service.updateStatut(10L, "PROFORMA");

        verify(proformaService, never()).validerEnvoi(any());
    }

    @Test
    void ouvertureStepProformaEnvoieLeProformaSiPasEncoreVisibleClient() {
        ReflectionTestUtils.setField(service, "proformaService", proformaService);

        Proforma proforma = Proforma.builder().id(55L).numero("DK-PF-55").visibleClient(false).build();
        OrdreReparation ordre = OrdreReparation.builder()
                .id(10L)
                .numero("DK-OR-10")
                .statut(StatutOrdreReparation.PROFORMA)
                .proforma(proforma)
                .build();

        when(ordreReparationRepository.findById(10L)).thenReturn(Optional.of(ordre));
        when(ordreTravailRepository.existsByOrdreReparationId(10L)).thenReturn(false);
        when(proformaRepository.findByOrdreReparationId(10L)).thenReturn(Optional.of(proforma));

        service.getStepProforma(10L);

        verify(proformaService).validerEnvoi(55L);
    }
}
