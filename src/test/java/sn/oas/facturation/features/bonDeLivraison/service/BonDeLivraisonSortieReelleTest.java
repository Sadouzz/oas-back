package sn.oas.facturation.features.bonDeLivraison.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import sn.oas.facturation.features.bonDeLivraison.data.entity.BonDeLivraison;
import sn.oas.facturation.features.bonDeLivraison.repository.BonDeLivraisonRepository;
import sn.oas.facturation.features.bonDeSortie.data.entity.BonDeSortie;
import sn.oas.facturation.features.bonDeSortie.data.entity.LigneBonDeSortiePiece;
import sn.oas.facturation.features.bonDeSortie.repository.BonDeSortieRepository;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.facture.data.entity.Facture;
import sn.oas.facturation.features.facture.repository.FactureRepository;
import sn.oas.facturation.features.fiscal.data.entity.FiscalConfiguration;
import sn.oas.facturation.features.fiscal.service.FiscalConfigurationService;
import sn.oas.facturation.features.noteDePrix.repository.NoteDePrixRepository;
import sn.oas.facturation.features.ordreReparation.data.entity.OrdreReparation;
import sn.oas.facturation.features.ordreReparation.data.enums.StatutOrdreReparation;
import sn.oas.facturation.features.ordreReparation.repository.OrdreReparationRepository;
import sn.oas.facturation.features.ordreTravail.data.entity.OrdreTravail;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.data.entity.PieceMouvement;
import sn.oas.facturation.features.piecedetache.data.enums.TypeMouvement;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.repository.PieceMouvementRepository;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;
import sn.oas.facturation.shared.documentNumber.DocumentType;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BonDeLivraisonSortieReelleTest {

    @Mock BonDeLivraisonRepository repository;
    @Mock BonDeSortieRepository bsRepository;
    @Mock OrdreReparationRepository orRepository;
    @Mock FactureRepository factureRepository;
    @Mock NoteDePrixRepository noteRepository;
    @Mock UserRepository userRepository;
    @Mock DocumentNumberGeneratorService numberGenerator;
    @Mock FiscalConfigurationService fiscalService;
    @Mock PieceDetacheRepository pieceRepository;
    @Mock PieceMouvementRepository mouvementRepository;

    @InjectMocks BonDeLivraisonServiceImpl service;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void creationBlDiminueStockReelEtTraceUniquementHistoriquePieces() {
        PDP pdp = new PDP();
        pdp.setId(42L);
        pdp.setReference("REF-42");
        pdp.setDesignation("Filtre à huile");
        pdp.setStockMagasin(5.0);
        pdp.setStockAtelier(5.0);
        pdp.setQteReelle(10.0);

        Client client = Client.builder().id(1L).firstName("Awa").lastName("Diop").build();
        Vehicule vehicule = Vehicule.builder().immatriculation("DK-123-AB").client(client).build();
        OrdreReparation ordre = OrdreReparation.builder()
                .id(10L)
                .numero("DK-OR-10")
                .client(client)
                .vehicule(vehicule)
                .statut(StatutOrdreReparation.ORDRE_DE_TRAVAIL)
                .build();
        OrdreTravail ot = OrdreTravail.builder().id(20L).ordreReparation(ordre).client(client).vehicule(vehicule).build();
        BonDeSortie bs = BonDeSortie.builder()
                .id(30L)
                .reference("BS-30")
                .ordreReparation(ordre)
                .ordreTravail(ot)
                .client(client)
                .vehicule(vehicule)
                .lignesBonDeSortiePieces(List.of(
                        LigneBonDeSortiePiece.builder().piece(pdp).quantite(3).prix(5000).tauxRemise(BigDecimal.ZERO).build()
                ))
                .lignesBonDeSortieMainDoeuvres(List.of())
                .build();

        FiscalConfiguration fiscal = new FiscalConfiguration();
        fiscal.setTvaRate(new BigDecimal("18"));

        when(repository.findByOrdreReparationId(10L)).thenReturn(Optional.empty());
        when(numberGenerator.generateNextNumber(DocumentType.BL)).thenReturn("DK-BL-1");
        when(fiscalService.getCurrent()).thenReturn(fiscal);
        when(fiscalService.calculateRate(any(), any())).thenReturn(new BigDecimal("2700"));
        when(repository.save(any(BonDeLivraison.class))).thenAnswer(inv -> inv.getArgument(0));
        when(pieceRepository.save(any(PDP.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mouvementRepository.save(any(PieceMouvement.class))).thenAnswer(inv -> inv.getArgument(0));

        BonDeLivraison bl = service.creerOuMettreAJourDepuisBonDeSortie(bs, ot);

        assertNotNull(bl);
        assertEquals(7.0, pdp.getQteReelle());

        ArgumentCaptor<PieceMouvement> mvtCaptor = ArgumentCaptor.forClass(PieceMouvement.class);
        verify(mouvementRepository).save(mvtCaptor.capture());
        PieceMouvement mvt = mvtCaptor.getValue();
        assertEquals(TypeMouvement.SORTIE_REELLE, mvt.getType());
        assertEquals(3.0, mvt.getQuantite());
        assertEquals(7.0, mvt.getStockReelApres());
        assertEquals("Bon de livraison", mvt.getTypeDocument());
        assertEquals("DK-BL-1", mvt.getNumDocument());
    }

    @Test
    void conversionBlEnFactureNeRediminuePasLeStockReel() {
        PDP pdp = new PDP();
        pdp.setId(42L);
        pdp.setQteReelle(7.0);

        Client client = Client.builder().id(1L).firstName("Awa").lastName("Diop").build();
        Vehicule vehicule = Vehicule.builder().immatriculation("DK-123-AB").client(client).build();
        OrdreReparation ordre = OrdreReparation.builder()
                .id(10L)
                .statut(StatutOrdreReparation.BL)
                .client(client)
                .vehicule(vehicule)
                .build();
        BonDeLivraison bl = BonDeLivraison.builder()
                .id(100L)
                .numero("DK-BL-1")
                .ordreReparation(ordre)
                .client(client)
                .vehicule(vehicule)
                .tvaApplicable(false)
                .montantHT(new BigDecimal("15000"))
                .montantTVA(BigDecimal.ZERO)
                .montantTTC(new BigDecimal("15000"))
                .montantTotal(new BigDecimal("15000"))
                .lignesFacturationPieces(new ArrayList<>())
                .lignesFacturationMainDoeuvres(new ArrayList<>())
                .build();
        bl.getLignesFacturationPieces().add(LigneFacturationPiece.builder()
                .facturation(bl).piece(pdp).quantite(3).prix(5000).tauxRemise(BigDecimal.ZERO).build());

        FiscalConfiguration fiscal = new FiscalConfiguration();
        fiscal.setTvaRate(new BigDecimal("18"));
        fiscal.setTimbreFiscalRate(new BigDecimal("1"));

        when(orRepository.findByIdForFacturation(10L)).thenReturn(Optional.of(ordre));
        when(repository.findByOrdreReparationId(10L)).thenReturn(Optional.of(bl));
        when(repository.findByIdForConversion(100L)).thenReturn(Optional.of(bl));
        when(factureRepository.findFirstByOrdreReparationId(10L)).thenReturn(Optional.empty());
        when(fiscalService.getCurrent()).thenReturn(fiscal);
        when(fiscalService.calculateRate(any(), any())).thenReturn(new BigDecimal("150"));
        when(numberGenerator.generateNextNumber(DocumentType.FC)).thenReturn("DK-FAC-1");
        when(factureRepository.save(any(Facture.class))).thenAnswer(inv -> inv.getArgument(0));

        service.creerFactureDepuisOrdre(10L, null);

        assertEquals(7.0, pdp.getQteReelle());
        assertTrue(Boolean.TRUE.equals(bl.getTvaApplicable()));
        assertEquals(new BigDecimal("150"), bl.getMontantTVA());
        assertEquals(new BigDecimal("15150"), bl.getMontantTTC());
        verifyNoInteractions(pieceRepository, mouvementRepository);
    }

    @Test
    void conversionBlEnNoteDePrixMetLaTvaDuBlAZero() {
        Client client = Client.builder().id(1L).firstName("Awa").lastName("Diop").build();
        Vehicule vehicule = Vehicule.builder().immatriculation("DK-123-AB").client(client).build();
        OrdreReparation ordre = OrdreReparation.builder()
                .id(10L)
                .statut(StatutOrdreReparation.BL)
                .client(client)
                .vehicule(vehicule)
                .build();
        BonDeLivraison bl = BonDeLivraison.builder()
                .id(101L)
                .numero("DK-BL-2")
                .ordreReparation(ordre)
                .client(client)
                .vehicule(vehicule)
                .tvaApplicable(true)
                .montantHT(new BigDecimal("10000"))
                .montantTVA(new BigDecimal("1800"))
                .montantTTC(new BigDecimal("11800"))
                .montantTotal(new BigDecimal("11800"))
                .lignesFacturationPieces(new ArrayList<>())
                .lignesFacturationMainDoeuvres(new ArrayList<>())
                .build();

        when(repository.findByIdForConversion(101L)).thenReturn(Optional.of(bl));
        when(numberGenerator.generateNextNumber(DocumentType.NP)).thenReturn("DK-NP-1");
        when(noteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.convertirEnNoteDePrix(101L);

        assertFalse(Boolean.TRUE.equals(bl.getTvaApplicable()));
        assertEquals(BigDecimal.ZERO, bl.getMontantTVA());
        assertEquals(new BigDecimal("10000"), bl.getMontantTTC());
        assertEquals(new BigDecimal("10000"), bl.getMontantTotal());
    }
}
