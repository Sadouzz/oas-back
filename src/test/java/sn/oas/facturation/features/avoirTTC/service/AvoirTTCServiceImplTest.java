package sn.oas.facturation.features.avoirTTC.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sn.oas.facturation.features.avoirTTC.data.entity.AvoirTTC;
import sn.oas.facturation.features.avoirTTC.dto.AvoirTTCCreateRequest;
import sn.oas.facturation.features.avoirTTC.repository.AvoirTTCRepository;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.facturation.data.enums.StatutFacturation;
import sn.oas.facturation.features.facturation.dto.DocumentRetournableResponseDto;
import sn.oas.facturation.features.facturation.dto.LigneFacturationMainDoeuvreRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationPieceRequest;
import sn.oas.facturation.features.facturation.service.AvoirRetourSupport;
import sn.oas.facturation.features.facture.data.entity.Facture;
import sn.oas.facturation.features.facture.data.enums.StatutPaiement;
import sn.oas.facturation.features.facture.repository.FactureRepository;
import sn.oas.facturation.features.fiscal.service.FiscalConfigurationService;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.main_doeuvre.data.entity.CategorieMainDoeuvre;
import sn.oas.facturation.features.main_doeuvre.data.entity.MainDoeuvre;
import sn.oas.facturation.features.noteDePrix.repository.NoteDePrixRepository;
import sn.oas.facturation.features.pdfGenerator.service.HtmlToPdfService;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.repository.PieceMouvementRepository;
import sn.oas.facturation.features.recu.repository.RecuRepository;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;
import sn.oas.facturation.shared.documentNumber.DocumentType;
import sn.oas.facturation.shared.tenant.GarageContextResolver;
import sn.oas.facturation.shared.exception.BadRequestException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AvoirTTCServiceImplTest {

    @Mock AvoirTTCRepository avoirTTCRepository;
    @Mock FactureRepository factureRepository;
    @Mock NoteDePrixRepository noteDePrixRepository;
    @Mock RecuRepository recuRepository;
    @Mock UserRepository userRepository;
    @Mock GarageRepository garageRepository;
    @Mock PieceDetacheRepository pieceDetacheRepository;
    @Mock PieceMouvementRepository pieceMouvementRepository;
    @Mock DocumentNumberGeneratorService documentNumberGeneratorService;
    @Mock GarageContextResolver garageContextResolver;
    @Mock HtmlToPdfService htmlToPdfService;
    @Mock FiscalConfigurationService fiscalConfigurationService;

    private AvoirTTCServiceImpl service;

    @BeforeEach
    void setUp() {
        AvoirRetourSupport support = new AvoirRetourSupport(
                pieceDetacheRepository,
                pieceMouvementRepository,
                factureRepository,
                noteDePrixRepository,
                recuRepository);
        service = new AvoirTTCServiceImpl(
                avoirTTCRepository,
                factureRepository,
                userRepository,
                garageContextResolver,
                documentNumberGeneratorService,
                htmlToPdfService,
                fiscalConfigurationService,
                support);
    }

    @Test
    void creeAvoirTtcAvecPrixFactureIncrementeQteReelleEtPasseFactureAValiderSansValider() {
        Garage garage = Garage.builder().prefixe("DK").nom("Dakar").build();
        garage.setId(1L);
        Client client = Client.builder().id(10L).firstName("Ousman").lastName("SADJO").build();
        Vehicule vehicule = Vehicule.builder().immatriculation("DK-1234-AA").marque("BMW").modele("X5").client(client).build();
        vehicule.setId(20L);

        PDP pdp = new PDP();
        pdp.setId(100L);
        pdp.setDesignation("Plaquettes de frein");
        pdp.setReference("REF-PF-100");
        // Simulation après BS (magasin 9, atelier 2) et Facture de 2 unités (qteReelle descendue à 9)
        pdp.setStockMagasin(9.0);
        pdp.setStockAtelier(2.0);
        pdp.setQteReelle(9.0);

        CategorieMainDoeuvre catMo = new CategorieMainDoeuvre();
        catMo.setNom("Mécanique");
        MainDoeuvre mo = new MainDoeuvre();
        mo.setId(200L);
        mo.setCategorie(catMo);
        mo.setPrix(99999.0); // Tarif catalogue actuel différent du tarif facturé !

        // Facture :
        // Pièces : 2 x 10 000 avec remise ligne 10 % = 18 000 ; remise client 5 % sur pièces = 900 => net pièces = 17 100
        // MO : 2 h x 5 000 = 10 000
        // HT = 27 100 ; TVA 18 % = 4 878 ; TTC = Total = 31 978
        Facture facture = Facture.builder()
                .id(50L)
                .numero("DK-FC-2026-0050")
                .garage(garage)
                .client(client)
                .vehicule(vehicule)
                .kilometrage(120000.0)
                .statut(StatutFacturation.EN_ATTENTE)
                .tauxRemiseClient(new BigDecimal("5.00"))
                .montantRemiseClient(new BigDecimal("900.00"))
                .montantHT(new BigDecimal("27100.00"))
                .tvaApplicable(true)
                .montantTVA(new BigDecimal("4878.00"))
                .montantTimbre(BigDecimal.ZERO)
                .montantTTC(new BigDecimal("31978.00"))
                .montantTotal(new BigDecimal("31978.00"))
                .montantPaye(BigDecimal.ZERO)
                .resteAPayer(new BigDecimal("31978.00"))
                .statutPaiement(StatutPaiement.NON_PAYE)
                .lignesFacturationPieces(new ArrayList<>())
                .lignesFacturationMainDoeuvres(new ArrayList<>())
                .build();

        LigneFacturationPiece lpFacture = LigneFacturationPiece.builder()
                .id(501L)
                .facturation(facture)
                .piece(pdp)
                .isCustom(false)
                .designationPds("Plaquettes de frein")
                .quantite(2)
                .prix(10000)
                .tauxRemise(new BigDecimal("10.00"))
                .build();
        LigneFacturationMainDoeuvre lmFacture = LigneFacturationMainDoeuvre.builder()
                .id(502L)
                .facturation(facture)
                .mainDoeuvre(mo)
                .nbreHeure(2)
                .tarifHoraire(5000)
                .tauxRemise(BigDecimal.ZERO)
                .build();
        facture.getLignesFacturationPieces().add(lpFacture);
        facture.getLignesFacturationMainDoeuvres().add(lmFacture);

        when(factureRepository.findByIdForPaiement(50L)).thenReturn(Optional.of(facture));
        when(documentNumberGeneratorService.generateNextNumber(eq(garage), eq(DocumentType.AT)))
                .thenReturn("DK-AT-2026-0001", "DK-AT-2026-0002");
        when(avoirTTCRepository.saveAndFlush(any(AvoirTTC.class))).thenAnswer(inv -> {
            AvoirTTC a = inv.getArgument(0);
            a.setId(901L);
            return a;
        });
        when(recuRepository.findFirstByClientIdAndDateFinIsNullOrderByIdDesc(10L)).thenReturn(Optional.empty());

        // 1er avoir : retour de 1 pièce + 1 h MO (le front envoie un faux prix 999999 qui DOIT être ignoré)
        LigneFacturationPieceRequest reqPiece = new LigneFacturationPieceRequest();
        reqPiece.setLigneSourceId(501L);
        reqPiece.setQuantite(1);
        reqPiece.setPrix(999999);

        LigneFacturationMainDoeuvreRequest reqMo = new LigneFacturationMainDoeuvreRequest();
        reqMo.setLigneSourceId(502L);
        reqMo.setNbreHeure(1);
        reqMo.setTarifHoraire(888888);

        AvoirTTCCreateRequest createReq1 = new AvoirTTCCreateRequest();
        createReq1.setFactureId(50L);
        createReq1.setRemarque("Retour partiel");
        createReq1.setLignesPieces(List.of(reqPiece));
        createReq1.setLignesMainDoeuvres(List.of(reqMo));

        when(avoirTTCRepository.findByFactureIdOrderByDateCreationDesc(50L)).thenReturn(List.of());
        // Calcul attendu du 1er avoir (exactement la moitié de la facture) :
        // Pièce net = 9000, remise client 5% = 450 => 8550 + MO 5000 = HT 13550 ; TVA = 2439 ; Total = 15989
        when(avoirTTCRepository.sumMontantTotalByFactureId(50L)).thenReturn(new BigDecimal("15989.00"));

        AvoirTTC avoir1 = service.create(createReq1);

        assertEquals(10000, avoir1.getLignesFacturationPieces().get(0).getPrix());
        assertEquals(5000, avoir1.getLignesFacturationMainDoeuvres().get(0).getTarifHoraire());
        assertEquals(new BigDecimal("13550.00"), avoir1.getMontantHT());
        assertEquals(new BigDecimal("2439.00"), avoir1.getMontantTVA());
        assertEquals(new BigDecimal("15989.00"), avoir1.getMontantTotal());

        // Vérification stock : magasin 9 -> 10, qteReelle 9 -> 10 (PAS 10 + 2 = 12 !)
        assertEquals(10.0, pdp.getStockMagasin());
        assertEquals(10.0, pdp.getQteReelle());

        // Facture partiellement couverte : resteAPayer = 15989, statutPaiement reste NON_PAYE (0 encaissé)
        assertEquals(new BigDecimal("15989.00"), facture.getResteAPayer());
        assertEquals(StatutPaiement.NON_PAYE, facture.getStatutPaiement());
        assertNull(facture.getDateValidation());

        // Vérification des quantités restantes retournables (1 pièce restante, 1 h MO restante)
        when(factureRepository.findById(50L)).thenReturn(Optional.of(facture));
        when(avoirTTCRepository.findByFactureIdOrderByDateCreationDesc(50L)).thenReturn(List.of(avoir1));

        DocumentRetournableResponseDto retournables = service.getLignesRetournables(50L);
        assertEquals(1, retournables.getLignesPieces().get(0).getQuantiteRestante());
        assertEquals(1, retournables.getLignesMainDoeuvres().get(0).getNbreHeureRestant());

        // Tentative de retourner 2 pièces alors qu'il n'en reste qu'1 -> rejeté !
        LigneFacturationPieceRequest reqTrop = new LigneFacturationPieceRequest();
        reqTrop.setLigneSourceId(501L);
        reqTrop.setQuantite(2);
        AvoirTTCCreateRequest badReq = new AvoirTTCCreateRequest();
        badReq.setFactureId(50L);
        badReq.setLignesPieces(List.of(reqTrop));
        assertThrows(BadRequestException.class, () -> service.create(badReq));

        // 2e avoir : retour du reste (1 pièce + 1 h MO) -> solde le reste à payer à 0
        when(avoirTTCRepository.sumMontantTotalByFactureId(50L)).thenReturn(new BigDecimal("31978.00"));
        service.create(createReq1);

        assertEquals(new BigDecimal("0.00"), facture.getResteAPayer());
        // Statut A_VALIDER : statutPaiement = PAYE mais dateValidation reste NULL (seul l'utilisateur peut valider)
        assertEquals(StatutPaiement.PAYE, facture.getStatutPaiement());
        assertNull(facture.getDateValidation());
    }
}
