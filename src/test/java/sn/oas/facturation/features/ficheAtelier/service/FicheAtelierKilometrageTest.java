package sn.oas.facturation.features.ficheAtelier.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.repository.ClientRepository;
import sn.oas.facturation.features.client.service.PolitiqueFinanciereClientService;
import sn.oas.facturation.features.ficheAtelier.data.entity.FicheAtelier;
import sn.oas.facturation.features.ficheAtelier.dto.FicheAtelierRequest;
import sn.oas.facturation.features.ficheAtelier.repository.FicheAtelierPdfRepository;
import sn.oas.facturation.features.ficheAtelier.repository.FicheAtelierRepository;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.notification.service.AgentNotificationService;
import sn.oas.facturation.features.notification.service.NotificationService;
import sn.oas.facturation.features.ordreReparation.repository.OrdreReparationRepository;
import sn.oas.facturation.features.ordreReparation.service.OrdreReparationService;
import sn.oas.facturation.features.rendezvous.data.entity.RendezVous;
import sn.oas.facturation.features.rendezvous.repository.DemandeDerogationPlafondRepository;
import sn.oas.facturation.features.rendezvous.repository.RendezVousRepository;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.features.vehicule.repository.VehiculeRepository;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;
import sn.oas.facturation.shared.exception.BadRequestException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FicheAtelierKilometrageTest {
    private static final String SIGNATURE = "data:image/png;base64,AAAA";

    @Mock FicheAtelierRepository ficheAtelierRepository;
    @Mock RendezVousRepository rendezVousRepository;
    @Mock DemandeDerogationPlafondRepository demandeDerogationPlafondRepository;
    @Mock ClientRepository clientRepository;
    @Mock PolitiqueFinanciereClientService politiqueFinanciereClientService;
    @Mock VehiculeRepository vehiculeRepository;
    @Mock OrdreReparationRepository ordreReparationRepository;
    @Mock OrdreReparationService ordreReparationService;
    @Mock DocumentNumberGeneratorService documentNumberGeneratorService;
    @Mock ApplicationEventPublisher eventPublisher;
    @Mock FicheAtelierPdfService ficheAtelierPdfService;
    @Mock FicheAtelierPdfRepository pdfRepository;
    @Mock AgentNotificationService agentNotificationService;
    @Mock NotificationService notificationService;
    @InjectMocks FicheAtelierServiceImpl service;

    private Client client;
    private Vehicule vehicule;

    @BeforeEach
    void setUp() {
        client = new Client();
        client.setId(1L);
        vehicule = new Vehicule();
        vehicule.setId(2L);
        vehicule.setClient(client);
        vehicule.setActif(true);
        vehicule.setKilometrage(50_000d);
        lenient().when(ficheAtelierRepository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void laCreationReporteLeKilometrageSurLeVehicule() {
        creer(62_000);

        assertEquals(62_000d, vehicule.getKilometrage());
        verify(vehiculeRepository).save(vehicule);
    }

    @Test
    void laCreationExigeNomTelephoneEtKilometrage() {
        for (FicheAtelierRequest incomplete : new FicheAtelierRequest[] {
                requete(null), requete(0), sansNom(), sansTelephone() }) {
            incomplete.setConditionsAcceptees(true);
            assertThrows(BadRequestException.class, () -> service.create(incomplete));
        }

        assertEquals(50_000d, vehicule.getKilometrage());
        verify(vehiculeRepository, never()).save(any());
    }

    @Test
    void laCorrectionDeLaDerniereFicheEstReportee() {
        modifier(62_000, 61_000);

        assertEquals(61_000d, vehicule.getKilometrage());
    }

    @Test
    void uneAncienneFicheNeFaitPasReculerLeCompteur() {
        when(ficheAtelierRepository.existsByVehiculeIdAndIdGreaterThan(2L, 7L)).thenReturn(true);

        modifier(30_000, 31_000);

        assertEquals(50_000d, vehicule.getKilometrage());
    }

    @Test
    void modifierLesRemarquesNeTouchePasAuVehicule() {
        modifier(30_000, 30_000);

        assertEquals(50_000d, vehicule.getKilometrage());
        verify(vehiculeRepository, never()).save(any());
    }

    private FicheAtelierRequest sansNom() {
        FicheAtelierRequest request = requete(62_000);
        request.setNomChauffeur(" ");
        return request;
    }

    private FicheAtelierRequest sansTelephone() {
        FicheAtelierRequest request = requete(62_000);
        request.setTelephoneChauffeur("");
        return request;
    }

    private void creer(Integer kilometrage) {
        RendezVous rendezVous = new RendezVous();
        rendezVous.setId(3L);
        rendezVous.setClient(client);
        rendezVous.setVehicule(vehicule);
        rendezVous.setGarage(new Garage());
        when(clientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(client));
        when(vehiculeRepository.findByIdForOwnershipChange(2L)).thenReturn(Optional.of(vehicule));
        when(rendezVousRepository.findById(3L)).thenReturn(Optional.of(rendezVous));
        FicheAtelierRequest request = requete(kilometrage);
        request.setRendezVousId(3L);
        request.setConditionsAcceptees(true);
        request.setSignatureBase64(SIGNATURE);
        request.setSignatureReceptionnaireBase64(SIGNATURE);
        service.create(request);
    }

    private void modifier(Integer avant, Integer apres) {
        FicheAtelier fiche = FicheAtelier.builder().id(7L).vehicule(vehicule).kilometrage(avant).build();
        when(ficheAtelierRepository.findById(7L)).thenReturn(Optional.of(fiche));
        service.update(7L, requete(apres));
        assertEquals(apres, fiche.getKilometrage());
    }

    private FicheAtelierRequest requete(Integer kilometrage) {
        FicheAtelierRequest request = new FicheAtelierRequest();
        request.setClientId(1L);
        request.setVehiculeId(2L);
        request.setNomChauffeur("Awa Diop");
        request.setTelephoneChauffeur("+221770000000");
        request.setKilometrage(kilometrage);
        return request;
    }
}
