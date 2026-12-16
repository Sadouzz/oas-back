package sn.oas.facturation.features.avoirHT.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sn.oas.facturation.features.avoirHT.data.entity.AvoirHT;
import sn.oas.facturation.features.avoirHT.dto.request.AvoirHTCreateRequest;
import sn.oas.facturation.features.avoirHT.repository.AvoirHTRepository;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.facturation.data.enums.StatutFacturation;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.facturation.dto.AvoirUpdateRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationMainDoeuvreRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationPieceRequest;
import sn.oas.facturation.features.facturation.service.AvoirRetourSupport;
import sn.oas.facturation.features.facture.data.enums.StatutPaiement;
import sn.oas.facturation.features.facture.repository.FactureRepository;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix;
import sn.oas.facturation.features.noteDePrix.repository.NoteDePrixRepository;
import sn.oas.facturation.features.pdfGenerator.service.HtmlToPdfService;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.repository.PieceMouvementRepository;
import sn.oas.facturation.features.recu.repository.RecuRepository;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;
import sn.oas.facturation.shared.tenant.GarageContextResolver;
import sn.oas.facturation.shared.documentNumber.DocumentType;
import sn.oas.facturation.shared.exception.BadRequestException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AvoirHTServiceImplTest {

    @Mock AvoirHTRepository avoirHTRepository;
    @Mock NoteDePrixRepository noteDePrixRepository;
    @Mock FactureRepository factureRepository;
    @Mock RecuRepository recuRepository;
    @Mock UserRepository userRepository;
    @Mock GarageRepository garageRepository;
    @Mock PieceDetacheRepository pieceDetacheRepository;
    @Mock PieceMouvementRepository pieceMouvementRepository;
    @Mock DocumentNumberGeneratorService documentNumberGeneratorService;
    @Mock GarageContextResolver garageContextResolver;
    @Mock HtmlToPdfService htmlToPdfService;

    private AvoirHTServiceImpl service;

    @BeforeEach
    void setUp() {
        AvoirRetourSupport support = new AvoirRetourSupport(
                pieceDetacheRepository,
                pieceMouvementRepository,
                factureRepository,
                noteDePrixRepository,
                recuRepository);
        service = new AvoirHTServiceImpl(
                avoirHTRepository,
                noteDePrixRepository,
                userRepository,
                garageContextResolver,
                documentNumberGeneratorService,
                htmlToPdfService,
                support);
    }

    @Test
    void creeEtSupprimeAvoirHtSurNoteDePrixEtBloqueSuppressionSiNoteValidee() {
        Garage garage = Garage.builder().prefixe("DK").build();
        garage.setId(1L);
        Client client = Client.builder().id(11L).firstName("Fatou").lastName("DIOP").build();

        PDP pdp = new PDP();
        pdp.setId(300L);
        pdp.setDesignation("Filtre à huile");
        pdp.setReference("REF-FH-300");
        pdp.setStockMagasin(5.0);
        pdp.setStockAtelier(1.0);
        pdp.setQteReelle(5.0);

        // Note de prix = 1 pièce à 15 000 + montantAutre 2 000 = 17 000
        NoteDePrix note = NoteDePrix.builder()
                .id(80L)
                .numero("DK-NP-2026-0080")
                .garage(garage)
                .client(client)
                .statut(StatutFacturation.EN_ATTENTE)
                .montantAutre(new BigDecimal("2000"))
                .montantHT(new BigDecimal("17000"))
                .montantTotal(new BigDecimal("17000"))
                .montantPaye(BigDecimal.ZERO)
                .resteAPayer(new BigDecimal("17000"))
                .statutPaiement(StatutPaiement.NON_PAYE)
                .lignesFacturationPieces(new ArrayList<>())
                .lignesFacturationMainDoeuvres(new ArrayList<>())
                .build();

        LigneFacturationPiece lpNote = LigneFacturationPiece.builder()
                .id(801L)
                .facturation(note)
                .piece(pdp)
                .quantite(1)
                .prix(15000)
                .build();
        note.getLignesFacturationPieces().add(lpNote);

        when(noteDePrixRepository.findByIdForPaiement(80L)).thenReturn(Optional.of(note));
        when(avoirHTRepository.findByNoteDePrixIdOrderByDateCreationDesc(80L)).thenReturn(List.of());
        when(documentNumberGeneratorService.generateNextNumber(eq(garage), eq(DocumentType.AH)))
                .thenReturn("DK-AH-2026-0001");
        when(avoirHTRepository.saveAndFlush(any(AvoirHT.class))).thenAnswer(inv -> {
            AvoirHT a = inv.getArgument(0);
            a.setId(950L);
            return a;
        });
        when(avoirHTRepository.sumMontantTotalByNoteDePrixId(80L)).thenReturn(new BigDecimal("15000"));
        when(recuRepository.findFirstByClientIdAndDateFinIsNullOrderByIdDesc(11L)).thenReturn(Optional.empty());

        LigneFacturationPieceRequest reqPiece = new LigneFacturationPieceRequest();
        reqPiece.setPieceId(300L);
        reqPiece.setQuantite(1);
        reqPiece.setPrix(1); // Ignoré !

        AvoirHTCreateRequest req = new AvoirHTCreateRequest();
        req.setNoteDePrixId(80L);
        req.setLignesPieces(List.of(reqPiece));

        AvoirHT avoir = service.create(req);

        assertEquals(new BigDecimal("15000"), avoir.getMontantHT());
        assertEquals(new BigDecimal("15000"), avoir.getMontantTotal());
        // montantAutre (2000) reste dû sur la note de prix !
        assertEquals(new BigDecimal("2000"), note.getResteAPayer());
        assertEquals(6.0, pdp.getStockMagasin());
        assertEquals(6.0, pdp.getQteReelle());

        // Suppression de l'avoir : annule l'entrée en stock et restaure resteAPayer = 17000
        when(avoirHTRepository.findById(950L)).thenReturn(Optional.of(avoir));
        when(avoirHTRepository.sumMontantTotalByNoteDePrixId(80L)).thenReturn(BigDecimal.ZERO);

        service.delete(950L);
        assertEquals(5.0, pdp.getStockMagasin());
        assertEquals(5.0, pdp.getQteReelle());
        assertEquals(new BigDecimal("17000"), note.getResteAPayer());

        // Si la note de prix est déjà validée par l'agent, la suppression de l'avoir est bloquée
        note.setDateValidation(LocalDateTime.now());
        assertThrows(BadRequestException.class, () -> service.delete(950L));
    }

    @Test
    void modifieAvoirHtEnAjoutantEtRetirantDesLignesAvecAjustementDuStock() {
        Garage garage = Garage.builder().prefixe("DK").build();
        garage.setId(1L);
        Client client = Client.builder().id(11L).firstName("Fatou").lastName("DIOP").build();

        PDP pdp = new PDP();
        pdp.setId(300L);
        pdp.setDesignation("Filtre à huile");
        pdp.setReference("REF-FH-300");
        pdp.setStockMagasin(6.0); // 5 + 1 déjà rentrée par l'avoir initial
        pdp.setStockAtelier(0.0);
        pdp.setQteReelle(6.0);

        // Note : 3 pièces à 10 000 + 4 h de main-d'œuvre à 5 000 = 50 000
        NoteDePrix note = NoteDePrix.builder()
                .id(80L)
                .numero("DK-NP-2026-0080")
                .garage(garage)
                .client(client)
                .statut(StatutFacturation.EN_ATTENTE)
                .montantHT(new BigDecimal("50000"))
                .montantTotal(new BigDecimal("50000"))
                .montantPaye(BigDecimal.ZERO)
                .resteAPayer(new BigDecimal("40000"))
                .statutPaiement(StatutPaiement.NON_PAYE)
                .lignesFacturationPieces(new ArrayList<>())
                .lignesFacturationMainDoeuvres(new ArrayList<>())
                .build();
        note.getLignesFacturationPieces().add(LigneFacturationPiece.builder()
                .id(801L).facturation(note).piece(pdp).quantite(3).prix(10000).build());
        note.getLignesFacturationMainDoeuvres().add(LigneFacturationMainDoeuvre.builder()
                .id(802L).facturation(note).nbreHeure(4).tarifHoraire(5000).build());

        // Avoir existant : 1 pièce retournée (10 000)
        AvoirHT avoir = AvoirHT.builder()
                .id(950L)
                .numero("DK-AH-2026-0001")
                .noteDePrix(note)
                .client(client)
                .garage(garage)
                .kilometrage(0.0)
                .statut(StatutFacturation.ACCEPTE)
                .montantHT(new BigDecimal("10000"))
                .montantTotal(new BigDecimal("10000"))
                .lignesFacturationPieces(new ArrayList<>())
                .lignesFacturationMainDoeuvres(new ArrayList<>())
                .build();
        avoir.getLignesFacturationPieces().add(LigneFacturationPiece.builder()
                .id(9501L).facturation(avoir).ligneSourceId(801L).piece(pdp).quantite(1).prix(10000).build());

        when(avoirHTRepository.findById(950L)).thenReturn(Optional.of(avoir));
        when(noteDePrixRepository.findByIdForPaiement(80L)).thenReturn(Optional.of(note));
        when(avoirHTRepository.findByNoteDePrixIdOrderByDateCreationDesc(80L)).thenReturn(List.of(avoir));
        when(avoirHTRepository.saveAndFlush(any(AvoirHT.class))).thenAnswer(inv -> inv.getArgument(0));
        when(recuRepository.findFirstByClientIdAndDateFinIsNullOrderByIdDesc(11L)).thenReturn(Optional.empty());

        // 1) La ligne existante (référencée par son id d'avoir) passe à 2 pièces et on ajoute 2 h de MO
        LigneFacturationPieceRequest piece = new LigneFacturationPieceRequest();
        piece.setId(9501L);
        piece.setQuantite(2);
        LigneFacturationMainDoeuvreRequest mo = new LigneFacturationMainDoeuvreRequest();
        mo.setLigneSourceId(802L);
        mo.setNbreHeure(2);
        AvoirUpdateRequest req = new AvoirUpdateRequest();
        req.setLignesPieces(List.of(piece));
        req.setLignesMainDoeuvres(List.of(mo));
        when(avoirHTRepository.sumMontantTotalByNoteDePrixId(80L)).thenReturn(new BigDecimal("30000"));

        service.update(950L, req);

        assertEquals(new BigDecimal("30000"), avoir.getMontantHT());
        assertEquals(1, avoir.getLignesFacturationPieces().size());
        assertEquals(2, avoir.getLignesFacturationPieces().get(0).getQuantite());
        assertEquals(801L, avoir.getLignesFacturationPieces().get(0).getLigneSourceId());
        assertEquals(1, avoir.getLignesFacturationMainDoeuvres().size());
        assertEquals(7.0, pdp.getStockMagasin()); // +1 seulement (écart)
        assertEquals(new BigDecimal("20000"), note.getResteAPayer());

        // 2) Retour à 1 pièce, sans main-d'œuvre : le stock redescend de 1
        LigneFacturationPieceRequest uneSeule = new LigneFacturationPieceRequest();
        uneSeule.setLigneSourceId(801L);
        uneSeule.setQuantite(1);
        AvoirUpdateRequest req2 = new AvoirUpdateRequest();
        req2.setLignesPieces(List.of(uneSeule));
        when(avoirHTRepository.sumMontantTotalByNoteDePrixId(80L)).thenReturn(new BigDecimal("10000"));

        service.update(950L, req2);

        assertEquals(new BigDecimal("10000"), avoir.getMontantHT());
        assertTrue(avoir.getLignesFacturationMainDoeuvres().isEmpty());
        assertEquals(6.0, pdp.getStockMagasin());

        // 3) Dépasser la quantité facturée (3) est refusé
        LigneFacturationPieceRequest trop = new LigneFacturationPieceRequest();
        trop.setLigneSourceId(801L);
        trop.setQuantite(4);
        AvoirUpdateRequest req3 = new AvoirUpdateRequest();
        req3.setLignesPieces(List.of(trop));
        assertThrows(BadRequestException.class, () -> service.update(950L, req3));

        // 4) Note validée : modification bloquée
        note.setDateValidation(LocalDateTime.now());
        assertThrows(BadRequestException.class, () -> service.update(950L, req2));
    }
}
