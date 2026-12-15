package sn.oas.facturation.features.bonDeSortie.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import sn.oas.facturation.features.bonDeSortie.data.entity.BonDeSortie;
import sn.oas.facturation.features.bonDeSortie.data.entity.BonDeSortieHistorique;
import sn.oas.facturation.features.bonDeSortie.data.entity.LigneBonDeSortiePiece;
import sn.oas.facturation.features.bonDeSortie.data.enums.StatutBon;
import sn.oas.facturation.features.bonDeSortie.repository.BonDeSortieHistoriqueRepository;
import sn.oas.facturation.features.bonDeSortie.repository.BonDeSortieRepository;
import sn.oas.facturation.features.bonDeSortie.service.BonDeSortieServiceImpl;
import sn.oas.facturation.features.facture.service.FactureService;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.notification.service.AgentNotificationService;
import sn.oas.facturation.features.ordreReparation.repository.OrdreReparationRepository;
import sn.oas.facturation.features.ordreTravail.repository.OrdreTravailRepository;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.data.entity.PieceMouvement;
import sn.oas.facturation.features.piecedetache.data.enums.TypeMouvement;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.repository.PieceMouvementRepository;
import sn.oas.facturation.features.piecedetache.service.CataloguePiecePricingPolicy;
import sn.oas.facturation.features.piecedetache.service.StockThresholdNotificationService;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.features.vehicule.repository.VehiculeRepository;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;

@ExtendWith(MockitoExtension.class)
class BonDeSortieStockValidationTest {

    @Mock BonDeSortieRepository bonDeSortieRepository;
    @Mock PieceDetacheRepository pieceDetacheRepository;
    @Mock PieceMouvementRepository pieceMouvementRepository;
    @Mock VehiculeRepository vehiculeRepository;
    @Mock UserRepository userRepository;
    @Mock OrdreReparationRepository ordreReparationRepository;
    @Mock FactureService factureService;
    @Mock AgentNotificationService agentNotificationService;
    @Mock StockThresholdNotificationService stockThresholdNotificationService;
    @Mock DocumentNumberGeneratorService documentNumberGeneratorService;
    @Mock BonDeSortieHistoriqueRepository bonDeSortieHistoriqueRepository;
    @Mock sn.oas.facturation.features.main_doeuvre.repository.MainDoeuvreRepository mainDoeuvreRepository;
    @Mock OrdreTravailRepository ordreTravailRepository;
    @Mock CataloguePiecePricingPolicy cataloguePiecePricingPolicy;
    @Mock EntityManager entityManager;

    @InjectMocks BonDeSortieServiceImpl service;

    private Agent agent;
    private BonDeSortie bon;
    private PDP piece;

    @BeforeEach
    void setUp() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "entityManager", entityManager);
        Garage garage = Garage.builder().nom("Garage test").localite("Dakar").prefixe("STK01").build();
        garage.setId(10L);
        agent = Agent.builder().username("magasin@test.sn").role(Role.AGENT_MAGASIN).garage(garage).build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(agent, "", agent.getAuthorities()));
        when(userRepository.findByUsername("magasin@test.sn")).thenReturn(Optional.of(agent));

        piece = PDP.builder().reference("REF-PDP-1").designation("Filtre").stockMagasin(5.0)
                .stockAtelier(1.0).qteReelle(6.0).build();
        piece.setId(20L);
        piece.setGarage(garage);
        Vehicule vehicule = Vehicule.builder().immatriculation("DK-TEST-01").build();
        vehicule.setId(30L);
        bon = BonDeSortie.builder().reference("BS-STOCK-1").statut(StatutBon.EN_ATTENTE)
                .garage(garage).vehicule(vehicule).lignesBonDeSortiePieces(new ArrayList<>()).build();
        bon.setId(40L);
        bon.addLignePiece(LigneBonDeSortiePiece.builder().piece(piece).designation("Filtre")
                .quantite(3).prix(1000).build());

        when(bonDeSortieRepository.findById(40L)).thenReturn(Optional.of(bon));
        when(bonDeSortieRepository.findByIdForUpdate(40L)).thenReturn(Optional.of(bon));
        org.mockito.Mockito.lenient().when(bonDeSortieRepository.save(any(BonDeSortie.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        org.mockito.Mockito.lenient().when(pieceDetacheRepository.findByIdForUpdate(20L))
                .thenReturn(Optional.of(piece));
        org.mockito.Mockito.lenient().when(pieceDetacheRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        org.mockito.Mockito.lenient().when(pieceMouvementRepository.save(any(PieceMouvement.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        org.mockito.Mockito.lenient().when(bonDeSortieHistoriqueRepository.save(any(BonDeSortieHistorique.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validationTransfereLeManquantPuisSortLaQuantiteDemandeeEtTraceLesDeuxMouvements() {
        ArgumentCaptor<PieceMouvement> mouvements = ArgumentCaptor.forClass(PieceMouvement.class);

        BonDeSortie resultat = service.valider(40L);

        assertEquals(StatutBon.VALIDE, resultat.getStatut());
        assertEquals(3.0, piece.getStockMagasin());
        assertEquals(0.0, piece.getStockAtelier());
        assertEquals(6.0, piece.getQteReelle());
        verify(pieceMouvementRepository, org.mockito.Mockito.times(2)).save(mouvements.capture());
        assertEquals(TypeMouvement.SORTIE_MAGASIN, mouvements.getAllValues().get(0).getType());
        assertEquals(2.0, mouvements.getAllValues().get(0).getQuantite());
        assertEquals(TypeMouvement.SORTIE_ATELIER, mouvements.getAllValues().get(1).getType());
        assertEquals(3.0, mouvements.getAllValues().get(1).getQuantite());
        verify(bonDeSortieHistoriqueRepository).save(any(BonDeSortieHistorique.class));
    }

    @Test
    void stockInsuffisantRefuseLeBonAvantToutMouvementOuMutation() {
        piece.setStockMagasin(1.0);
        piece.setStockAtelier(0.5);
        piece.setQteReelle(1.5);

        assertThrows(IllegalArgumentException.class, () -> service.valider(40L));

        assertEquals(1.0, piece.getStockMagasin());
        assertEquals(0.5, piece.getStockAtelier());
        assertEquals(1.5, piece.getQteReelle());
        assertEquals(StatutBon.EN_ATTENTE, bon.getStatut());
        verifyNoInteractions(pieceMouvementRepository, bonDeSortieHistoriqueRepository,
                stockThresholdNotificationService);
        verify(pieceDetacheRepository, never()).save(any());
        verify(bonDeSortieRepository, never()).save(any());
    }

    @Test
    void retourAvantValidationRestitueLeStockEtSupprimeLaLigneDuBon() {
        piece.setStockMagasin(1.0);
        piece.setStockAtelier(3.0);
        piece.setQteReelle(4.0);

        BonDeSortie resultat = service.retournerPiece(40L, 20L);

        assertEquals(4.0, piece.getStockMagasin());
        assertEquals(0.0, piece.getStockAtelier());
        assertEquals(0, resultat.getLignesBonDeSortiePieces().size());
        ArgumentCaptor<PieceMouvement> mouvement = ArgumentCaptor.forClass(PieceMouvement.class);
        verify(pieceMouvementRepository).save(mouvement.capture());
        assertEquals(TypeMouvement.RETOUR_MAGASIN, mouvement.getValue().getType());
        assertEquals(3.0, mouvement.getValue().getQuantite());
        verify(bonDeSortieHistoriqueRepository).save(any(BonDeSortieHistorique.class));
    }

    @Test
    void retourSurBonValideEstRefuseSansMouvementDeStock() {
        bon.setStatut(StatutBon.VALIDE);

        assertThrows(IllegalStateException.class, () -> service.retournerPiece(40L, 20L));

        assertEquals(5.0, piece.getStockMagasin());
        assertEquals(1.0, piece.getStockAtelier());
        verifyNoInteractions(pieceMouvementRepository, bonDeSortieHistoriqueRepository);
    }
}
