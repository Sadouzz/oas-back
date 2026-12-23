package sn.oas.facturation.features.bonDeSortie.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import sn.oas.facturation.features.user.service.GarageAccess;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.bonDeSortie.data.entity.BonDeSortie;
import sn.oas.facturation.features.bonDeSortie.data.entity.LigneBonDeSortiePiece;
import sn.oas.facturation.features.bonDeSortie.data.entity.LigneBonDeSortieMainDoeuvre;

import sn.oas.facturation.features.bonDeSortie.data.entity.BonDeSortieHistorique;
import sn.oas.facturation.features.bonDeSortie.repository.BonDeSortieHistoriqueRepository;
import sn.oas.facturation.features.facture.service.FactureService;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.data.entity.PieceDetache;
import sn.oas.facturation.features.piecedetache.data.entity.PieceMouvement;
import sn.oas.facturation.features.proforma.data.entity.Proforma;
import sn.oas.facturation.features.bonDeSortie.data.enums.StatutBon;
import sn.oas.facturation.features.piecedetache.data.enums.TypeMouvement;
import sn.oas.facturation.features.bonDeSortie.dto.BonDeSortieRequest;
import sn.oas.facturation.features.bonDeSortie.dto.LignePieceRequest;
import sn.oas.facturation.features.bonDeSortie.dto.LigneMainDoeuvreRequest;

import sn.oas.facturation.features.bonDeSortie.repository.BonDeSortieRepository;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.service.CataloguePiecePricingPolicy;
import sn.oas.facturation.features.piecedetache.repository.PieceMouvementRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.features.vehicule.repository.VehiculeRepository;
import sn.oas.facturation.features.ordreReparation.data.entity.OrdreReparation;
import sn.oas.facturation.features.ordreReparation.data.enums.StatutOrdreReparation;
import sn.oas.facturation.features.ordreReparation.repository.OrdreReparationRepository;
import sn.oas.facturation.features.notification.service.AgentNotificationService;
import sn.oas.facturation.features.main_doeuvre.data.entity.MainDoeuvre;
import sn.oas.facturation.features.main_doeuvre.repository.MainDoeuvreRepository;
import sn.oas.facturation.features.ordreTravail.data.entity.OrdreTravail;
import sn.oas.facturation.features.ordreTravail.data.enums.StatutOrdreTravail;
import sn.oas.facturation.features.ordreTravail.repository.OrdreTravailRepository;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@Service
@RequiredArgsConstructor
public class BonDeSortieServiceImpl implements BonDeSortieService {

    @PersistenceContext
    private EntityManager entityManager;

    private final BonDeSortieRepository bonDeSortieRepository;
    private final PieceDetacheRepository pieceDetacheRepository;
    private final PieceMouvementRepository pieceMouvementRepository;
    private final VehiculeRepository vehiculeRepository;
    private final UserRepository userRepository;
    private final OrdreReparationRepository ordreReparationRepository;
    private final FactureService factureService;
    private final AgentNotificationService agentNotificationService;
    private final sn.oas.facturation.features.piecedetache.service.StockThresholdNotificationService stockThresholdNotificationService;
    private final sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService documentNumberGeneratorService;
    private final BonDeSortieHistoriqueRepository bonDeSortieHistoriqueRepository;
    private final MainDoeuvreRepository mainDoeuvreRepository;
    private final OrdreTravailRepository ordreTravailRepository;
    private final CataloguePiecePricingPolicy cataloguePiecePricingPolicy;


    @Transactional
    @Override
    public BonDeSortie creer(BonDeSortieRequest request) {
        validerRequest(request);
        Agent agentEmetteur = getAgentConnecte();

        Client client = getClient(request.clientId());
        Vehicule vehicule = getVehicule(request.vehiculeId());
        sn.oas.facturation.features.vehicule.service.VehiculeActivationPolicy.requireActive(vehicule);

        if (!vehicule.getClient().getId().equals(client.getId())) {
            throw new IllegalArgumentException("Le véhicule ne correspond pas au client");
        }

        OrdreTravail ot = request.ordreTravailId() == null ? null : ordreTravailRepository.findByIdForUpdate(request.ordreTravailId()).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new IllegalArgumentException("Ordre de travail introuvable"));
        OrdreReparation fiche = request.ordreReparationId() != null
                ? ordreReparationRepository.findById(request.ordreReparationId()).map(GarageAccess::inCurrentGarage)
                    .orElseThrow(() -> new IllegalArgumentException("Ordre de réparation introuvable"))
                : ot != null ? ot.getOrdreReparation() : ordreReparationRepository
                    .findFirstByVehiculeIdAndStatutNotIn(vehicule.getId(), List.of(StatutOrdreReparation.LIVRE))
                    .orElseThrow(() -> new IllegalArgumentException("Un ordre de réparation actif est obligatoire pour créer un bon de sortie"));
        if (ot == null && fiche != null) {
            ot = ordreTravailRepository.findByOrdreReparationId(fiche.getId())
                    .map(ordre -> ordreTravailRepository.findByIdForUpdate(ordre.getId()).map(GarageAccess::inCurrentGarage)
                            .orElseThrow(() -> new IllegalArgumentException("Ordre de travail introuvable")))
                    .orElse(null);
        }
        if (fiche == null || fiche.getVehicule() == null || !fiche.getVehicule().getId().equals(vehicule.getId())) {
            throw new IllegalArgumentException("L'ordre de réparation ne correspond pas au véhicule sélectionné");
        }
        if (fiche.getClient() != null && !fiche.getClient().getId().equals(client.getId())) {
            throw new IllegalArgumentException("L'ordre de réparation ne correspond pas au client sélectionné");
        }
        if (ot != null && (ot.getVehicule() == null || !ot.getVehicule().getId().equals(vehicule.getId())
                || (ot.getClient() != null && !ot.getClient().getId().equals(client.getId()))
                || (ot.getOrdreReparation() != null && !ot.getOrdreReparation().getId().equals(fiche.getId())))) {
            throw new IllegalArgumentException("L'ordre de travail ne correspond pas au client, au véhicule ou à l'ordre de réparation sélectionné");
        }

        if (fiche != null && bonDeSortieRepository.existsByOrdreReparationId(fiche.getId())) {
            throw new IllegalArgumentException("Un bon de sortie existe déjà pour cet ordre de réparation (" + fiche.getNumero() + "). Un OR ne peut avoir qu'un seul bon de sortie.");
        }
        if (ot != null && bonDeSortieRepository.existsByOrdreTravailId(ot.getId())) {
            throw new IllegalArgumentException("Un bon de sortie existe déjà pour cet ordre de travail (" + ot.getNumero() + "). Un OT ne peut avoir qu'un seul bon de sortie.");
        }

        Proforma proformaAssocie = ot != null && ot.getProforma() != null ? ot.getProforma()
                : (fiche != null ? fiche.getProforma() : null);

        BonDeSortie bon = null;
        if (ot != null) {
            List<BonDeSortie> existants = bonDeSortieRepository.findByOrdreTravailIdOrderByDateDesc(ot.getId());
            if (existants.stream().anyMatch(b -> b.getStatut() == StatutBon.VALIDE)) {
                throw new IllegalStateException("Le bon de sortie de cet ordre de travail est déjà validé et ne peut plus être modifié.");
            }
            bon = existants.stream().filter(b -> b.getStatut() == StatutBon.EN_ATTENTE).findFirst().orElse(null);
            if (bon == null && existants.isEmpty() && fiche != null) {
                List<BonDeSortie> bonsNonLies = bonDeSortieRepository.findByOrdreReparationIdOrderByDateDesc(fiche.getId()).stream()
                        .filter(b -> b.getOrdreTravail() == null)
                        .toList();
                if (bonsNonLies.stream().anyMatch(b -> b.getStatut() == StatutBon.VALIDE)) {
                    throw new IllegalStateException("Un bon de sortie validé existe déjà pour cet ordre de réparation; il ne peut plus être modifié.");
                }
                BonDeSortie candidatNonLie = bonsNonLies.stream()
                        .filter(b -> b.getStatut() == StatutBon.EN_ATTENTE)
                        .findFirst().orElse(null);
                if (candidatNonLie != null) {
                    bon = bonDeSortieRepository.findByIdForUpdate(candidatNonLie.getId()).map(GarageAccess::inCurrentGarage).orElse(null);
                    if (bon != null) {
                        entityManager.refresh(bon, LockModeType.PESSIMISTIC_WRITE);
                        if (bon.getStatut() == StatutBon.VALIDE) {
                            throw new IllegalStateException("Un bon de sortie validé existe déjà pour cet ordre de réparation; il ne peut plus être modifié.");
                        }
                        if (bon.getOrdreTravail() != null || bon.getStatut() != StatutBon.EN_ATTENTE) bon = null;
                    }
                    if (bon != null) bon.setOrdreTravail(ot);
                }
            }
            if (bon == null && !existants.isEmpty()) {
                throw new IllegalStateException("Le bon de sortie de cet ordre de travail est déjà validé et ne peut plus être modifié.");
            }
            if (bon != null && (bon.getClient() == null || !bon.getClient().getId().equals(client.getId())
                    || bon.getVehicule() == null || !bon.getVehicule().getId().equals(vehicule.getId()))) {
                throw new IllegalStateException("Le bon de sortie existant ne correspond pas au client ou au véhicule de cet ordre.");
            }
        }
        boolean nouveauBon = bon == null;
        if (nouveauBon) {
            bon = BonDeSortie.builder()
                    .reference(genererReference())
                    .client(client)
                    .vehicule(vehicule)
                    .agentEmetteur(agentEmetteur)
                    .garage(agentEmetteur != null ? agentEmetteur.getGarage() : null)
                    .remarque(request.remarque())
                    .tvaApplicable(false)
                    .montantTVA(BigDecimal.ZERO)
                    .montantTTC(BigDecimal.ZERO)
                    .ordreReparation(fiche)
                    .ordreTravail(ot)
                    .proforma(proformaAssocie)
                    .build();
        }
        List<LigneBonDeSortiePiece> nouvellesLignesPieces = new ArrayList<>();
        List<LigneBonDeSortieMainDoeuvre> nouvellesLignesMainDoeuvres = new ArrayList<>();

        if (request.lignesPieces() != null) {
            for (LignePieceRequest ligneReq : consoliderPdsIdentiques(request.lignesPieces())) {
                if (ligneReq.quantite() == null || ligneReq.quantite() <= 0) {
                    throw new IllegalArgumentException("La quantité doit être supérieure à zéro");
                }
                PieceDetache piece = null;
                String designation;
                Double prix;
                Long ligneSourceId;
                if (ligneReq.pieceId() == null) {
                    if (ligneReq.designation() == null || ligneReq.designation().isBlank()) {
                        throw new IllegalArgumentException("Une pièce du catalogue ou une désignation PDS est obligatoire");
                    }
                    designation = ligneReq.designation().trim();
                    ligneSourceId = resoudreLigneProformaSource(bon, null, designation, ligneReq.proformaLineId());
                    if (ligneSourceId != null) {
                        validerLigneProformaSource(bon, null, designation, ligneSourceId);
                        prix = trouverPrixUnitaireProforma(bon, null, designation, ligneSourceId);
                    } else {
                        prix = ligneReq.getEffectivePrix() != null ? ligneReq.getEffectivePrix() : 0.0;
                    }
                } else {
                    piece = pieceDetacheRepository.findById(ligneReq.pieceId()).map(GarageAccess::inCurrentGarage)
                            .orElseThrow(() -> new IllegalArgumentException("Pièce introuvable avec l'id : " + ligneReq.pieceId()));
                    piece = (PieceDetache) org.hibernate.Hibernate.unproxy(piece);
                    designation = (ligneReq.designation() != null && !ligneReq.designation().isBlank())
                            ? ligneReq.designation().trim() : piece.getDesignation();
                    ligneSourceId = resoudreLigneProformaSource(bon, piece, designation, ligneReq.proformaLineId());
                    validerLigneProformaSource(bon, piece, designation, ligneSourceId);
                    Double prixHistoriqueProforma = trouverPrixUnitaireProforma(bon, piece, designation, ligneSourceId);
                    prix = prixHistoriqueProforma != null
                            ? prixHistoriqueProforma
                            : cataloguePiecePricingPolicy.resolveForDocument(piece, ligneReq.getEffectivePrix());
                }
                if (prix == null || prix < 0) throw new IllegalArgumentException("Le prix unitaire ne peut pas être négatif");

                BigDecimal tauxRemise = BigDecimal.ZERO;
                if (ligneReq.getEffectiveRemise() != null && ligneReq.getEffectiveRemise() > 0) {
                    tauxRemise = BigDecimal.valueOf(ligneReq.getEffectiveRemise());
                } else if (ligneSourceId != null) {
                    tauxRemise = trouverTauxRemisePieceProforma(bon, piece, designation, ligneSourceId);
                } else if (ligneReq.tauxRemise() != null) {
                    tauxRemise = BigDecimal.valueOf(ligneReq.tauxRemise());
                }

                LigneBonDeSortiePiece ligne = LigneBonDeSortiePiece.builder().bonDeSortie(bon)
                        .piece(piece).designation(designation)
                        .quantite(ligneReq.quantite()).prix((int) Math.round(prix))
                        .tauxRemise(tauxRemise)
                        .proformaLineId(ligneSourceId)
                        .dateHeureSaisie(ligneReq.dateHeureSaisie())
                        .build();
                bon.addLignePiece(ligne);
                nouvellesLignesPieces.add(ligne);
            }
        }

        if (request.lignesMainDoeuvres() != null) {
            for (LigneMainDoeuvreRequest moReq : request.lignesMainDoeuvres()) {
                if (moReq.mainDoeuvreId() == null) {
                    throw new IllegalArgumentException("La main-d'œuvre sélectionnée est obligatoire");
                }
                MainDoeuvre mo = mainDoeuvreRepository.findById(moReq.mainDoeuvreId())
                        .orElseThrow(() -> new IllegalArgumentException("Main-d'œuvre introuvable avec l'id : " + moReq.mainDoeuvreId()));
                if (Boolean.TRUE.equals(mo.getIsArchived())) {
                    throw new IllegalArgumentException("Cette main-d'œuvre est archivée");
                }
                BigDecimal tauxRemise = tauxRemiseMainDoeuvre(bon, mo, moReq);
                if (ot != null && proformaAssocie != null
                        && proformaAssocie.getLignesFacturationMainDoeuvres() != null
                        && proformaAssocie.getLignesFacturationMainDoeuvres().stream()
                                .anyMatch(source -> source.getMainDoeuvre() != null
                                        && mo.getId().equals(source.getMainDoeuvre().getId()))) {
                    continue;
                }
                int nbreHeure = moReq.getEffectiveHeures();
                Double prixCatalogue = mo.getPrix() != null ? mo.getPrix() : 0.0;
                Double tarif = moReq.getEffectiveTarif() != null ? moReq.getEffectiveTarif() : prixCatalogue;
                if (tarif == null || tarif < 0) {
                    throw new IllegalArgumentException("Le tarif horaire ne peut pas être négatif");
                }
                String designation = moReq.designation() != null && !moReq.designation().isBlank()
                        ? moReq.designation().trim() : mo.getDescription();
                LigneBonDeSortieMainDoeuvre ligneMo = LigneBonDeSortieMainDoeuvre.builder()
                        .bonDeSortie(bon)
                        .mainDoeuvre(mo)
                        .description(designation)
                        .nbreHeure(nbreHeure)
                        .tarifHoraire((int) Math.round(tarif))
                        .tauxRemise(tauxRemise)
                        .proformaLineId(moReq.proformaLineId())
                        .dateHeureSaisie(moReq.dateHeureSaisie())
                        .build();
                bon.addLigneMainDoeuvre(ligneMo);
                nouvellesLignesMainDoeuvres.add(ligneMo);
            }
        }

        if (ot != null && proformaAssocie != null
                && proformaAssocie.getLignesFacturationMainDoeuvres() != null) {
            java.util.Set<Long> lignesSourceDejaAjoutees = new java.util.HashSet<>();
            for (LigneBonDeSortieMainDoeuvre ligne : bon.getLignesBonDeSortieMainDoeuvres()) {
                if (ligne.getProformaLineId() != null) lignesSourceDejaAjoutees.add(ligne.getProformaLineId());
            }
            for (LigneBonDeSortieMainDoeuvre ligne : nouvellesLignesMainDoeuvres) {
                if (ligne.getProformaLineId() != null) lignesSourceDejaAjoutees.add(ligne.getProformaLineId());
            }
            for (var source : proformaAssocie.getLignesFacturationMainDoeuvres()) {
                MainDoeuvre mainDoeuvre = source.getMainDoeuvre();
                if (mainDoeuvre == null || mainDoeuvre.getId() == null
                        || lignesSourceDejaAjoutees.contains(source.getId())) continue;
                if (Boolean.TRUE.equals(mainDoeuvre.getIsArchived())) {
                    throw new IllegalArgumentException("Une main-d'œuvre du proforma est archivée et ne peut pas être ajoutée au bon de sortie.");
                }
                LigneBonDeSortieMainDoeuvre ligneMo = LigneBonDeSortieMainDoeuvre.builder()
                        .bonDeSortie(bon)
                        .mainDoeuvre(mainDoeuvre)
                        .description(mainDoeuvre.getDescription())
                        .nbreHeure(source.getNbreHeure() != null && source.getNbreHeure() > 0 ? source.getNbreHeure() : 1)
                        .tarifHoraire(source.getTarifHoraire() != null ? source.getTarifHoraire() : 0)
                        .tauxRemise(source.getTauxRemise() != null ? source.getTauxRemise() : BigDecimal.ZERO)
                        .proformaLineId(source.getId())
                        .build();
                bon.addLigneMainDoeuvre(ligneMo);
                nouvellesLignesMainDoeuvres.add(ligneMo);
                lignesSourceDejaAjoutees.add(source.getId());
            }
        }

        if (nouvellesLignesPieces.isEmpty() && nouvellesLignesMainDoeuvres.isEmpty()) {
            throw new IllegalArgumentException("Le bon de sortie doit contenir au moins une nouvelle pièce ou main-d'œuvre.");
        }

        recalculerTotaux(bon);

        // Mouvement de stock à la création du BS : UNIQUEMENT les pièces PDP sortent du magasin vers l'atelier.
        // Les PDG, PDS et prestations de main-d'œuvre ne génèrent aucun mouvement de stock magasin.
        java.util.Set<Long> pdpVerrouillees = new java.util.HashSet<>();
        if (!nouvellesLignesPieces.isEmpty()) {
            for (LigneBonDeSortiePiece ligne : nouvellesLignesPieces) {
                PDP pdp = resolvePDP(ligne.getPiece());
                if (pdp != null) {
                    if (pdpVerrouillees.add(pdp.getId())) {
                        Long pdpId = pdp.getId();
                        PieceDetache pieceVerrouillee = pieceDetacheRepository.findByIdForUpdate(pdpId).map(GarageAccess::inCurrentGarage)
                                .orElseThrow(() -> new IllegalArgumentException("Pièce introuvable avec l'id : " + pdpId));
                        entityManager.refresh(pieceVerrouillee, LockModeType.PESSIMISTIC_WRITE);
                        pdp = resolvePDP(pieceVerrouillee);
                    }
                    double quantite = (double) ligne.getQuantite();

                    Double stockMagasinDisponible = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
                    if (stockMagasinDisponible < quantite) {
                        throw new IllegalArgumentException(
                                "Stock magasin insuffisant pour la pièce " + pdp.getDesignation()
                                        + ". Disponible : " + stockMagasinDisponible + ", demandé : " + quantite);
                    }

                    Double magasinAvant = stockMagasinDisponible;
                    Double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;

                    pdp.setStockMagasin(magasinAvant - quantite);
                    pdp.setStockAtelier(atelierAvant + quantite);
                    pieceDetacheRepository.save(pdp);
                    stockThresholdNotificationService.notifyIfThresholdCrossed(pdp, magasinAvant);

                    pieceMouvementRepository.save(PieceMouvement.builder()
                            .type(TypeMouvement.SORTIE_MAGASIN)
                            .quantite(quantite)
                            .stockMagasinAvant(magasinAvant)
                            .stockAtelierAvant(atelierAvant)
                            .stockMagasinApres(pdp.getStockMagasin())
                            .stockAtelierApres(pdp.getStockAtelier())
                            .stockReelApres(pdp.getQteReelle())
                            .prenom(agentEmetteur != null ? agentEmetteur.getFirstName() : "")
                            .nom(agentEmetteur != null ? agentEmetteur.getLastName() : "")
                            .numDocument(bon.getReference())
                            .typeDocument("Bon de sortie")
                            .numeroSerie(pdp.getReference())
                            .immatriculation(bon.getVehicule() != null ? bon.getVehicule().getImmatriculation() : "")
                            .motif("Création Bon de sortie " + bon.getReference())
                            .piece(pdp)
                            .agent(agentEmetteur)
                            .garage(bon.getGarage())
                            .build());
                }
            }
        }

        BonDeSortie saved = bonDeSortieRepository.save(bon);

        // Enregistre l'historique du BS pour chaque pièce PDP (PDG, PDS et main-d'œuvre commentés/exclus)
        boolean hasLines = false;
        if (!nouvellesLignesPieces.isEmpty()) {
            for (LigneBonDeSortiePiece ligne : nouvellesLignesPieces) {
                PDP pdp = resolvePDP(ligne.getPiece());
                if (pdp == null) {
                    // PDG et PDS commentés pour l'historique du bon de sortie : seul le stock PDP est tracé
                    /*
                    PieceDetache piece = ligne.getPiece() == null ? null : (PieceDetache) org.hibernate.Hibernate.unproxy(ligne.getPiece());
                    String designation = ligne.getDesignation() != null ? ligne.getDesignation()
                            : piece != null ? piece.getDesignation() : "";
                    String motif = "Attribution pièce pour BS " + saved.getReference();
                    bonDeSortieHistoriqueRepository.save(BonDeSortieHistorique
                            .builder()
                            .bonDeSortie(saved)
                            .piece(piece)
                            .quantite((double) ligne.getQuantite())
                            .stockMagasin(0.0)
                            .stockAtelier(0.0)
                            .qteReelle(0.0)
                            .prenom(agentEmetteur != null ? agentEmetteur.getFirstName() : "")
                            .nom(agentEmetteur != null ? agentEmetteur.getLastName() : "")
                            .numBs(saved.getReference())
                            .numeroSerie(piece != null ? piece.getReference() : "")
                            .immatriculation(saved.getVehicule() != null ? saved.getVehicule().getImmatriculation() : "")
                            .designation(designation)
                            .statut("SORTIE")
                            .motif(motif)
                            .agent(agentEmetteur)
                            .garage(saved.getGarage())
                            .build());
                    */
                    continue;
                }
                hasLines = true;
                PieceDetache piece = (PieceDetache) org.hibernate.Hibernate.unproxy(ligne.getPiece());
                String designation = ligne.getDesignation() != null ? ligne.getDesignation()
                        : piece != null ? piece.getDesignation() : "";
                String motif = "Sortie magasin vers atelier pour BS " + saved.getReference();
                bonDeSortieHistoriqueRepository.save(BonDeSortieHistorique
                        .builder()
                        .bonDeSortie(saved)
                        .piece(piece)
                        .quantite((double) ligne.getQuantite())
                        .stockMagasin(pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0)
                        .stockAtelier(pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0)
                        .qteReelle(pdp.getQteReelle() != null ? pdp.getQteReelle() : 0.0)
                        .prenom(agentEmetteur != null ? agentEmetteur.getFirstName() : "")
                        .nom(agentEmetteur != null ? agentEmetteur.getLastName() : "")
                        .numBs(saved.getReference())
                        .numeroSerie(piece != null ? piece.getReference() : "")
                        .immatriculation(saved.getVehicule() != null ? saved.getVehicule().getImmatriculation() : "")
                        .designation(designation)
                        .statut("SORTIE")
                        .motif(motif)
                        .agent(agentEmetteur)
                        .garage(saved.getGarage())
                        .build());
            }
        }

        /*if (!nouvellesLignesMainDoeuvres.isEmpty()) {
            hasLines = true;
            for (LigneBonDeSortieMainDoeuvre lmo : nouvellesLignesMainDoeuvres) {
                String desc = lmo.getDescription() != null ? lmo.getDescription()
                        : (lmo.getMainDoeuvre() != null ? lmo.getMainDoeuvre().getDescription() : "Main d'œuvre");
                bonDeSortieHistoriqueRepository.save(BonDeSortieHistorique
                        .builder()
                        .bonDeSortie(saved)
                        .quantite(lmo.getNbreHeure() != null ? lmo.getNbreHeure().doubleValue() : 1.0)
                        .stockMagasin(0.0)
                        .stockAtelier(0.0)
                        .qteReelle(0.0)
                        .prenom(agentEmetteur != null ? agentEmetteur.getFirstName() : "")
                        .nom(agentEmetteur != null ? agentEmetteur.getLastName() : "")
                        .numBs(saved.getReference())
                        .numeroSerie(lmo.getMainDoeuvre() != null && lmo.getMainDoeuvre().getId() != null ? "MO-" + lmo.getMainDoeuvre().getId() : "")
                        .immatriculation(saved.getVehicule() != null ? saved.getVehicule().getImmatriculation() : "")
                        .designation(desc)
                        .statut("MAIN_DOEUVRE")
                        .motif("Prestation main-d'œuvre pour BS " + saved.getReference())
                        .agent(agentEmetteur)
                        .garage(saved.getGarage())
                        .build());
            }
        }*/

        if (!hasLines) {
            bonDeSortieHistoriqueRepository.save(BonDeSortieHistorique
                    .builder()
                    .bonDeSortie(saved)
                    .prenom(agentEmetteur != null ? agentEmetteur.getFirstName() : "")
                    .nom(agentEmetteur != null ? agentEmetteur.getLastName() : "")
                    .numBs(saved.getReference())
                    .immatriculation(saved.getVehicule() != null ? saved.getVehicule().getImmatriculation() : "")
                    .statut("SORTIE")
                    .motif("Création du bon de sortie " + saved.getReference())
                    .agent(agentEmetteur)
                    .garage(saved.getGarage())
                    .build());
        }

        if (nouveauBon && saved.getOrdreReparation() != null) {
            fiche.addBonDeSortie(saved);
            ordreReparationRepository.save(fiche);
            agentNotificationService.notifyRoleInGarage(Role.AGENT_MAGASIN, saved.getGarage(),
                    "Nouveau Bon de Sortie",
                    "Le bon de sortie " + saved.getReference() + " est en attente de validation pour la fiche "
                            + fiche.getNumero());
        }
        if (saved.getOrdreTravail() != null && (nouveauBon || !saved.getOrdreTravail().getBonsDeSortie().contains(saved))) {
            OrdreTravail ordreTravail = saved.getOrdreTravail();
            ordreTravail.addBonDeSortie(saved);
            ordreTravailRepository.save(ordreTravail);
        }
        return saved;
    }

    @Transactional
    @Override
    public BonDeSortie update(Long id, BonDeSortieRequest request) {
        if (id == null) {
            throw new IllegalArgumentException("L'identifiant du bon de sortie est obligatoire");
        }
        validerRequest(request);

        BonDeSortie bon = bonDeSortieRepository.findByIdForUpdate(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new IllegalArgumentException("Bon de sortie introuvable avec l'id : " + id));
        entityManager.refresh(bon, LockModeType.PESSIMISTIC_WRITE);

        if (bon.getStatut() != StatutBon.EN_ATTENTE) {
            throw new IllegalStateException("Impossible de modifier un bon de sortie qui n'est plus en attente (statut : " + bon.getStatut() + ")");
        }

        if (bon.getOrdreTravail() != null) {
            ordreTravailRepository.findByIdForUpdate(bon.getOrdreTravail().getId()).map(GarageAccess::inCurrentGarage)
                    .orElseThrow(() -> new IllegalArgumentException("Ordre de travail introuvable"));
        }

        if (request.clientId() != null && bon.getClient() != null && !bon.getClient().getId().equals(request.clientId())) {
            throw new IllegalArgumentException("Le client ne correspond pas au bon de sortie existant");
        }
        if (request.vehiculeId() != null && bon.getVehicule() != null && !bon.getVehicule().getId().equals(request.vehiculeId())) {
            throw new IllegalArgumentException("Le véhicule ne correspond pas au bon de sortie existant");
        }

        Agent agentConnecte = getAgentConnecte();

        // 1. Restituer le stock magasin pour les pièces PDP précédemment sorties vers l'atelier
        java.util.Set<Long> pdpRestitueesVerrouillees = new java.util.HashSet<>();
        if (bon.getLignesBonDeSortiePieces() != null) {
            for (LigneBonDeSortiePiece ligne : bon.getLignesBonDeSortiePieces()) {
                PDP pdp = resolvePDP(ligne.getPiece());
                if (pdp != null && ligne.getQuantite() != null && ligne.getQuantite() > 0) {
                    Long pdpId = pdp.getId();
                    if (pdpRestitueesVerrouillees.add(pdpId)) {
                        PieceDetache pieceVerrouillee = pieceDetacheRepository.findByIdForUpdate(pdpId).map(GarageAccess::inCurrentGarage)
                                .orElseThrow(() -> new IllegalArgumentException("Pièce introuvable avec l'id : " + pdpId));
                        entityManager.refresh(pieceVerrouillee, LockModeType.PESSIMISTIC_WRITE);
                        pdp = resolvePDP(pieceVerrouillee);
                    } else {
                        pdp = getPDP(pdpId);
                    }

                    double quantite = (double) ligne.getQuantite();
                    Double magasinAvant = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
                    Double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;

                    pdp.setStockMagasin(magasinAvant + quantite);
                    pdp.setStockAtelier(Math.max(0.0, atelierAvant - quantite));
                    pieceDetacheRepository.save(pdp);

                    pieceMouvementRepository.save(PieceMouvement.builder()
                            .type(TypeMouvement.RETOUR_MAGASIN)
                            .quantite(quantite)
                            .stockMagasinAvant(magasinAvant)
                            .stockAtelierAvant(atelierAvant)
                            .stockMagasinApres(pdp.getStockMagasin())
                            .stockAtelierApres(pdp.getStockAtelier())
                            .stockReelApres(pdp.getQteReelle())
                            .prenom(agentConnecte != null ? agentConnecte.getFirstName() : "")
                            .nom(agentConnecte != null ? agentConnecte.getLastName() : "")
                            .numDocument(bon.getReference())
                            .typeDocument("Bon de sortie")
                            .numeroSerie(pdp.getReference())
                            .immatriculation(bon.getVehicule() != null ? bon.getVehicule().getImmatriculation() : "")
                            .motif("Mise à jour BS " + bon.getReference() + " - Annulation allocation précédente")
                            .piece(pdp)
                            .agent(agentConnecte)
                            .garage(bon.getGarage())
                            .build());
                }
            }
        }

        if (request.remarque() != null) {
            bon.setRemarque(request.remarque());
        }

        // 2. Nettoyer les anciennes lignes (orphanRemoval supprimera les enregistrements en base)
        bon.getLignesBonDeSortiePieces().clear();
        bon.getLignesBonDeSortieMainDoeuvres().clear();
        entityManager.flush();

        OrdreTravail ot = bon.getOrdreTravail();
        Proforma proformaAssocie = proformaLiee(bon);

        List<LigneBonDeSortiePiece> nouvellesLignesPieces = new ArrayList<>();
        List<LigneBonDeSortieMainDoeuvre> nouvellesLignesMainDoeuvres = new ArrayList<>();

        if (request.lignesPieces() != null) {
            for (LignePieceRequest ligneReq : consoliderPdsIdentiques(request.lignesPieces())) {
                if (ligneReq.quantite() == null || ligneReq.quantite() <= 0) {
                    throw new IllegalArgumentException("La quantité doit être supérieure à zéro");
                }
                PieceDetache piece = null;
                String designation;
                Double prix;
                Long ligneSourceId;
                if (ligneReq.pieceId() == null) {
                    if (ligneReq.designation() == null || ligneReq.designation().isBlank()) {
                        throw new IllegalArgumentException("Une pièce du catalogue ou une désignation PDS est obligatoire");
                    }
                    designation = ligneReq.designation().trim();
                    ligneSourceId = resoudreLigneProformaSource(bon, null, designation, ligneReq.proformaLineId());
                    if (ligneSourceId != null) {
                        validerLigneProformaSource(bon, null, designation, ligneSourceId);
                        prix = trouverPrixUnitaireProforma(bon, null, designation, ligneSourceId);
                    } else {
                        prix = ligneReq.getEffectivePrix() != null ? ligneReq.getEffectivePrix() : 0.0;
                    }
                } else {
                    piece = pieceDetacheRepository.findById(ligneReq.pieceId()).map(GarageAccess::inCurrentGarage)
                            .orElseThrow(() -> new IllegalArgumentException("Pièce introuvable avec l'id : " + ligneReq.pieceId()));
                    piece = (PieceDetache) org.hibernate.Hibernate.unproxy(piece);
                    designation = (ligneReq.designation() != null && !ligneReq.designation().isBlank())
                            ? ligneReq.designation().trim() : piece.getDesignation();
                    ligneSourceId = resoudreLigneProformaSource(bon, piece, designation, ligneReq.proformaLineId());
                    validerLigneProformaSource(bon, piece, designation, ligneSourceId);
                    Double prixHistoriqueProforma = trouverPrixUnitaireProforma(bon, piece, designation, ligneSourceId);
                    prix = prixHistoriqueProforma != null
                            ? prixHistoriqueProforma
                            : cataloguePiecePricingPolicy.resolveForDocument(piece, ligneReq.getEffectivePrix());
                }
                if (prix == null || prix < 0) throw new IllegalArgumentException("Le prix unitaire ne peut pas être négatif");

                BigDecimal tauxRemise = BigDecimal.ZERO;
                if (ligneReq.getEffectiveRemise() != null && ligneReq.getEffectiveRemise() > 0) {
                    tauxRemise = BigDecimal.valueOf(ligneReq.getEffectiveRemise());
                } else if (ligneSourceId != null) {
                    tauxRemise = trouverTauxRemisePieceProforma(bon, piece, designation, ligneSourceId);
                } else if (ligneReq.tauxRemise() != null) {
                    tauxRemise = BigDecimal.valueOf(ligneReq.tauxRemise());
                }

                LigneBonDeSortiePiece ligne = LigneBonDeSortiePiece.builder()
                        .bonDeSortie(bon)
                        .piece(piece)
                        .designation(designation)
                        .quantite(ligneReq.quantite())
                        .prix((int) Math.round(prix))
                        .tauxRemise(tauxRemise)
                        .proformaLineId(ligneSourceId)
                        .dateHeureSaisie(ligneReq.dateHeureSaisie())
                        .build();
                bon.addLignePiece(ligne);
                nouvellesLignesPieces.add(ligne);
            }
        }

        if (request.lignesMainDoeuvres() != null) {
            for (LigneMainDoeuvreRequest moReq : request.lignesMainDoeuvres()) {
                if (moReq.mainDoeuvreId() == null) {
                    throw new IllegalArgumentException("La main-d'œuvre sélectionnée est obligatoire");
                }
                MainDoeuvre mo = mainDoeuvreRepository.findById(moReq.mainDoeuvreId())
                        .orElseThrow(() -> new IllegalArgumentException("Main-d'œuvre introuvable avec l'id : " + moReq.mainDoeuvreId()));
                if (Boolean.TRUE.equals(mo.getIsArchived())) {
                    throw new IllegalArgumentException("Cette main-d'œuvre est archivée");
                }
                int nbreHeure = moReq.getEffectiveHeures();
                Double prixCatalogue = mo.getPrix() != null ? mo.getPrix() : 0.0;
                Double tarif = moReq.getEffectiveTarif() != null ? moReq.getEffectiveTarif() : prixCatalogue;
                if (tarif == null || tarif < 0) {
                    throw new IllegalArgumentException("Le tarif horaire ne peut pas être négatif");
                }
                String designation = moReq.designation() != null && !moReq.designation().isBlank()
                        ? moReq.designation().trim() : mo.getDescription();
                BigDecimal tauxRemise = tauxRemiseMainDoeuvre(bon, mo, moReq);

                LigneBonDeSortieMainDoeuvre ligneMo = LigneBonDeSortieMainDoeuvre.builder()
                        .bonDeSortie(bon)
                        .mainDoeuvre(mo)
                        .description(designation)
                        .nbreHeure(nbreHeure)
                        .tarifHoraire((int) Math.round(tarif))
                        .tauxRemise(tauxRemise)
                        .proformaLineId(moReq.proformaLineId())
                        .dateHeureSaisie(moReq.dateHeureSaisie())
                        .build();
                bon.addLigneMainDoeuvre(ligneMo);
                nouvellesLignesMainDoeuvres.add(ligneMo);
            }
        }

        if (nouvellesLignesPieces.isEmpty() && nouvellesLignesMainDoeuvres.isEmpty()) {
            throw new IllegalArgumentException("Le bon de sortie doit contenir au moins une pièce ou main-d'œuvre.");
        }

        recalculerTotaux(bon);

        // 3. Décrémenter le stock magasin et incrémenter le stock atelier pour les nouvelles pièces PDP
        java.util.Set<Long> nouvellesPdpVerrouillees = new java.util.HashSet<>();
        if (!nouvellesLignesPieces.isEmpty()) {
            for (LigneBonDeSortiePiece ligne : nouvellesLignesPieces) {
                PDP pdp = resolvePDP(ligne.getPiece());
                if (pdp != null) {
                    Long pdpId = pdp.getId();
                    if (nouvellesPdpVerrouillees.add(pdpId)) {
                        PieceDetache pieceVerrouillee = pieceDetacheRepository.findByIdForUpdate(pdpId).map(GarageAccess::inCurrentGarage)
                                .orElseThrow(() -> new IllegalArgumentException("Pièce introuvable avec l'id : " + pdpId));
                        entityManager.refresh(pieceVerrouillee, LockModeType.PESSIMISTIC_WRITE);
                        pdp = resolvePDP(pieceVerrouillee);
                    } else {
                        pdp = getPDP(pdpId);
                    }
                    double quantite = (double) ligne.getQuantite();

                    Double stockMagasinDisponible = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
                    if (stockMagasinDisponible < quantite) {
                        throw new IllegalArgumentException(
                                "Stock magasin insuffisant pour la pièce " + pdp.getDesignation()
                                        + ". Disponible : " + stockMagasinDisponible + ", demandé : " + quantite);
                    }

                    Double magasinAvant = stockMagasinDisponible;
                    Double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;

                    pdp.setStockMagasin(magasinAvant - quantite);
                    pdp.setStockAtelier(atelierAvant + quantite);
                    pieceDetacheRepository.save(pdp);
                    stockThresholdNotificationService.notifyIfThresholdCrossed(pdp, magasinAvant);

                    pieceMouvementRepository.save(PieceMouvement.builder()
                            .type(TypeMouvement.SORTIE_MAGASIN)
                            .quantite(quantite)
                            .stockMagasinAvant(magasinAvant)
                            .stockAtelierAvant(atelierAvant)
                            .stockMagasinApres(pdp.getStockMagasin())
                            .stockAtelierApres(pdp.getStockAtelier())
                            .stockReelApres(pdp.getQteReelle())
                            .prenom(agentConnecte != null ? agentConnecte.getFirstName() : "")
                            .nom(agentConnecte != null ? agentConnecte.getLastName() : "")
                            .numDocument(bon.getReference())
                            .typeDocument("Bon de sortie")
                            .numeroSerie(pdp.getReference())
                            .immatriculation(bon.getVehicule() != null ? bon.getVehicule().getImmatriculation() : "")
                            .motif("Mise à jour Bon de sortie " + bon.getReference())
                            .piece(pdp)
                            .agent(agentConnecte)
                            .garage(bon.getGarage())
                            .build());
                }
            }
        }

        BonDeSortie saved = bonDeSortieRepository.save(bon);

        bonDeSortieHistoriqueRepository.save(BonDeSortieHistorique
                .builder()
                .bonDeSortie(saved)
                .prenom(agentConnecte != null ? agentConnecte.getFirstName() : "")
                .nom(agentConnecte != null ? agentConnecte.getLastName() : "")
                .numBs(saved.getReference())
                .immatriculation(saved.getVehicule() != null ? saved.getVehicule().getImmatriculation() : "")
                .statut("MISE_A_JOUR")
                .motif("Mise à jour des lignes du bon de sortie " + saved.getReference())
                .agent(agentConnecte)
                .garage(saved.getGarage())
                .build());

        return saved;
    }

    @Transactional
    @Override
    public BonDeSortie valider(Long id) {
        BonDeSortie bon = getById(id);
        if (bon.getOrdreTravail() != null) {
            ordreTravailRepository.findByIdForUpdate(bon.getOrdreTravail().getId()).map(GarageAccess::inCurrentGarage)
                    .orElseThrow(() -> new IllegalArgumentException("Ordre de travail introuvable"));
        }
        bon = bonDeSortieRepository.findByIdForUpdate(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new IllegalArgumentException("Bon de sortie introuvable"));
        entityManager.refresh(bon, LockModeType.PESSIMISTIC_WRITE);
        Agent agentValidateur = getAgentConnecte();

        if (bon.getStatut() == StatutBon.VALIDE) {
            throw new IllegalStateException("Le bon de sortie " + bon.getReference() + " est déjà validé");
        }
        OrdreReparation ordre = bon.getOrdreReparation();
        OrdreTravail ordreTravail = bon.getOrdreTravail();
        if (ordreTravail == null && ordre != null) {
            ordreTravail = ordreTravailRepository.findByOrdreReparationId(ordre.getId()).orElse(null);
        }
        /*
        boolean reparationTerminee = ordreTravail != null
                ? ordreTravail.getStatut() == StatutOrdreTravail.TERMINE
                : ordre != null && (ordre.getStatut() == StatutOrdreReparation.BL
                        || ordre.getStatut() == StatutOrdreReparation.PAIEMENT
                        || ordre.getStatut() == StatutOrdreReparation.FACTURATION
                        || ordre.getStatut() == StatutOrdreReparation.PRET_A_LIVRER
                        || ordre.getStatut() == StatutOrdreReparation.LIVRE);
        if (!reparationTerminee) {
            throw new IllegalStateException("Le bon de sortie ne peut être validé qu'après la fin de la réparation");
        }
         */

        // A la validation du BS : vérification stricte du stock magasin et atelier.
        // Si les pièces nécessaires pour faire le mouvement ne sont pas là, même une seule, on bloque !
        java.util.Map<Long, Double> quantitesRequisesParPdp = new java.util.LinkedHashMap<>();
        java.util.Map<Long, PDP> pdpEntities = new java.util.LinkedHashMap<>();
        java.util.Map<Long, String> designations = new java.util.LinkedHashMap<>();
        java.util.Map<Long, String> references = new java.util.LinkedHashMap<>();

        if (bon.getLignesBonDeSortiePieces() != null) {
            for (LigneBonDeSortiePiece ligne : bon.getLignesBonDeSortiePieces()) {
                if (ligne.getPiece() == null) continue;
                PDP pdp = resolvePDP(ligne.getPiece());
                if (pdp != null) {
                    Long pdpId = pdp.getId();
                    if (!pdpEntities.containsKey(pdpId)) {
                        PieceDetache pieceVerrouillee = pieceDetacheRepository.findByIdForUpdate(pdpId).map(GarageAccess::inCurrentGarage)
                                .orElseThrow(() -> new IllegalArgumentException("Pièce introuvable en stock avec l'id : " + pdpId));
                        entityManager.refresh(pieceVerrouillee, LockModeType.PESSIMISTIC_WRITE);
                        PDP pdpVerrouille = resolvePDP(pieceVerrouillee);
                        pdpEntities.put(pdpId, pdpVerrouille != null ? pdpVerrouille : pdp);
                        designations.put(pdpId, (ligne.getDesignation() != null && !ligne.getDesignation().isBlank())
                                ? ligne.getDesignation() : pdp.getDesignation());
                        references.put(pdpId, pdp.getReference() != null ? pdp.getReference() : "");
                    }
                    double qte = (ligne.getQuantite() != null && ligne.getQuantite() > 0)
                            ? ligne.getQuantite().doubleValue() : 1.0;
                    quantitesRequisesParPdp.merge(pdpId, qte, Double::sum);
                }
            }
        }

        // Vérification atomique préalable : toutes les pièces nécessaires doivent être disponibles
        java.util.List<String> piecesManquantes = new java.util.ArrayList<>();
        for (java.util.Map.Entry<Long, Double> entry : quantitesRequisesParPdp.entrySet()) {
            Long pdpId = entry.getKey();
            Double quantiteRequise = entry.getValue();
            PDP pdp = pdpEntities.get(pdpId);

            Double atelier = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;
            Double magasin = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
            Double stockTotalDisponible = atelier + magasin;

            if (stockTotalDisponible < quantiteRequise) {
                String nomPiece = designations.get(pdpId);
                String refPiece = references.get(pdpId);
                String refLabel = (refPiece != null && !refPiece.isBlank()) ? " (Réf: " + refPiece + ")" : "";
                piecesManquantes.add(nomPiece + refLabel + " : " + formatQuantite(stockTotalDisponible)
                        + " disponible(s) en stock, " + formatQuantite(quantiteRequise) + " requis(e)(s)");
            }
        }

        if (!piecesManquantes.isEmpty()) {
            if (piecesManquantes.size() == 1) {
                throw new IllegalArgumentException("Stock magasin insuffisant pour valider le bon de sortie : "
                        + piecesManquantes.get(0) + ".");
            } else {
                throw new IllegalArgumentException("Stock magasin insuffisant pour valider le bon de sortie. Pièces manquantes : "
                        + String.join(" ; ", piecesManquantes) + ".");
            }
        }

        // Exécution des mouvements de stock pour chaque ligne PDP
        if (bon.getLignesBonDeSortiePieces() != null) {
            for (LigneBonDeSortiePiece ligne : bon.getLignesBonDeSortiePieces()) {
                if (ligne.getPiece() == null) continue;
                PDP pdpProxy = resolvePDP(ligne.getPiece());
                if (pdpProxy == null) continue;

                Long pdpId = pdpProxy.getId();
                PDP pdp = pdpEntities.get(pdpId);
                double quantite = (ligne.getQuantite() != null && ligne.getQuantite() > 0)
                        ? ligne.getQuantite().doubleValue() : 1.0;

                Double magasinAvant = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
                Double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;

                // Si le stock en atelier ne couvre pas cette ligne, transférer le complément depuis le magasin
                if (atelierAvant < quantite) {
                    double aTransferer = quantite - atelierAvant;
                    pdp.setStockMagasin(Math.max(0.0, magasinAvant - aTransferer));
                    pdp.setStockAtelier(atelierAvant + aTransferer);
                    pieceDetacheRepository.save(pdp);
                    stockThresholdNotificationService.notifyIfThresholdCrossed(pdp, magasinAvant);

                    pieceMouvementRepository.save(PieceMouvement.builder()
                            .type(TypeMouvement.SORTIE_MAGASIN)
                            .quantite(aTransferer)
                            .stockMagasinAvant(magasinAvant)
                            .stockAtelierAvant(atelierAvant)
                            .stockMagasinApres(pdp.getStockMagasin())
                            .stockAtelierApres(pdp.getStockAtelier())
                            .stockReelApres(pdp.getQteReelle())
                            .prenom(agentValidateur != null ? agentValidateur.getFirstName() : "")
                            .nom(agentValidateur != null ? agentValidateur.getLastName() : "")
                            .numDocument(bon.getReference())
                            .typeDocument("Bon de sortie")
                            .numeroSerie(pdp.getReference())
                            .immatriculation(bon.getVehicule() != null ? bon.getVehicule().getImmatriculation() : "")
                            .motif("Sortie magasin pour validation BS " + bon.getReference())
                            .piece(pdp)
                            .agent(agentValidateur)
                            .garage(bon.getGarage())
                            .build());

                    magasinAvant = pdp.getStockMagasin();
                    atelierAvant = pdp.getStockAtelier();
                }

                // Sortie atelier vers le véhicule
                pdp.setStockAtelier(Math.max(0.0, atelierAvant - quantite));
                pieceDetacheRepository.save(pdp);

                pieceMouvementRepository.save(PieceMouvement.builder()
                        .type(TypeMouvement.SORTIE_ATELIER)
                        .quantite(quantite)
                        .stockMagasinAvant(magasinAvant)
                        .stockAtelierAvant(atelierAvant)
                        .stockMagasinApres(pdp.getStockMagasin())
                        .stockAtelierApres(pdp.getStockAtelier())
                        .stockReelApres(pdp.getQteReelle())
                        .prenom(agentValidateur != null ? agentValidateur.getFirstName() : "")
                        .nom(agentValidateur != null ? agentValidateur.getLastName() : "")
                        .numDocument(bon.getReference())
                        .typeDocument("Bon de sortie")
                        .numeroSerie(pdp.getReference())
                        .immatriculation(bon.getVehicule() != null ? bon.getVehicule().getImmatriculation() : "")
                        .motif("Validation Bon de sortie " + bon.getReference())
                        .piece(pdp)
                        .agent(agentValidateur)
                        .garage(bon.getGarage())
                        .build());
            }
        }

        bon.setStatut(StatutBon.VALIDE);
        bon.setAgentValidateur(agentValidateur);
        bon.setDateValidation(LocalDateTime.now());

        // Enregistre l'historique du BS pour chaque pièce PDP (PDG, PDS et main-d'œuvre commentés/exclus)
        boolean hasPdpLines = false;
        if (bon.getLignesBonDeSortiePieces() != null && !bon.getLignesBonDeSortiePieces().isEmpty()) {
            for (LigneBonDeSortiePiece ligne : bon.getLignesBonDeSortiePieces()) {
                PDP pdpProxy = resolvePDP(ligne.getPiece());
                if (pdpProxy == null) {
                    continue; // PDG et PDS commentés pour l'historique
                }
                hasPdpLines = true;
                PDP pdp = pdpEntities.getOrDefault(pdpProxy.getId(), pdpProxy);
                PieceDetache piece = (PieceDetache) org.hibernate.Hibernate.unproxy(ligne.getPiece());
                String designation = ligne.getDesignation() != null ? ligne.getDesignation() : piece != null ? piece.getDesignation() : "";
                bonDeSortieHistoriqueRepository.save(BonDeSortieHistorique
                        .builder()
                        .bonDeSortie(bon)
                        .piece(piece)
                        .quantite((double) ligne.getQuantite())
                        .stockMagasin(pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0)
                        .stockAtelier(pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0)
                        .qteReelle(pdp.getQteReelle() != null ? pdp.getQteReelle() : 0.0)
                        .prenom(agentValidateur != null ? agentValidateur.getFirstName() : "")
                        .nom(agentValidateur != null ? agentValidateur.getLastName() : "")
                        .numBs(bon.getReference())
                        .numeroSerie(piece != null ? piece.getReference() : "")
                        .immatriculation(bon.getVehicule() != null ? bon.getVehicule().getImmatriculation() : "")
                        .designation(designation)
                        .statut("SORTIE ATELIER")
                        .motif("Validation du bon de sortie " + bon.getReference())
                        .agent(agentValidateur)
                        .garage(bon.getGarage())
                        .build());
            }
        }
        if (!hasPdpLines) {
            bonDeSortieHistoriqueRepository
                    .save(BonDeSortieHistorique.builder()
                            .bonDeSortie(bon)
                            .prenom(agentValidateur != null ? agentValidateur.getFirstName() : "")
                            .nom(agentValidateur != null ? agentValidateur.getLastName() : "")
                            .numBs(bon.getReference())
                            .immatriculation(bon.getVehicule() != null ? bon.getVehicule().getImmatriculation() : "")
                            .statut("SORTIE ATELIER")
                            .motif("Validation du bon de sortie " + bon.getReference())
                            .agent(agentValidateur)
                            .garage(bon.getGarage())
                            .build());
        }

        if (bon.getOrdreReparation() != null) {
            OrdreReparation fiche = bon.getOrdreReparation();
            if (fiche.getStatut() == StatutOrdreReparation.PROFORMA) {
                fiche.setStatut(StatutOrdreReparation.ORDRE_DE_TRAVAIL);
                agentNotificationService.notifyRoleInGarage(Role.CHEF_ATELIER, bon.getGarage(),
                        "Bon de sortie validé",
                        "Le bon de sortie " + bon.getReference() + " a été validé. La fiche " + fiche.getNumero()
                                + " est en cours d'exécution.");
                ordreReparationRepository.save(fiche);
            }
        }


        return bonDeSortieRepository.save(bon);
    }

    @Transactional
    @Override
    public BonDeSortie retournerPiece(Long id, Long pieceId) {
        BonDeSortie bon = getById(id);
        // Garder le même ordre de verrouillage que la création et la validation
        // (OT puis BS) empêche un retour concurrent de passer après validation.
        if (bon.getOrdreTravail() != null) {
            ordreTravailRepository.findByIdForUpdate(bon.getOrdreTravail().getId()).map(GarageAccess::inCurrentGarage)
                    .orElseThrow(() -> new IllegalArgumentException("Ordre de travail introuvable"));
        }
        bon = bonDeSortieRepository.findByIdForUpdate(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new IllegalArgumentException("Bon de sortie introuvable avec l'id : " + id));
        entityManager.refresh(bon, LockModeType.PESSIMISTIC_WRITE);
        Agent agentConnecte = getAgentConnecte();

        if (bon.getStatut() == StatutBon.VALIDE) {
            throw new IllegalStateException("Impossible d'effectuer un retour sur un bon de sortie déjà validé");
        }

        LigneBonDeSortiePiece ligneARetirer = null;
        for (LigneBonDeSortiePiece l : bon.getLignesBonDeSortiePieces()) {
            if (l.getPiece() != null && l.getPiece().getId().equals(pieceId)) {
                ligneARetirer = l;
                break;
            }
        }

        if (ligneARetirer == null) {
            throw new IllegalArgumentException("La pièce id=" + pieceId + " n'est pas présente dans ce bon de sortie");
        }

        PDP pdp = resolvePDP(ligneARetirer.getPiece());
        PieceDetache piece = pdp != null ? pdp : (PieceDetache) org.hibernate.Hibernate.unproxy(ligneARetirer.getPiece());
        double quantite = (double) ligneARetirer.getQuantite();

        if (pdp != null) {
            Long pdpId = pdp.getId();
            PieceDetache pieceVerrouillee = pieceDetacheRepository.findByIdForUpdate(pdpId).map(GarageAccess::inCurrentGarage)
                    .orElseThrow(() -> new IllegalArgumentException("Pièce introuvable avec l'id : " + pdpId));
            entityManager.refresh(pieceVerrouillee, LockModeType.PESSIMISTIC_WRITE);
            pdp = resolvePDP(pieceVerrouillee);
            piece = pdp;
            Double magasinAvant = pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0;
            Double atelierAvant = pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0;

            // Re-crédite le stock magasin et déduit le stock atelier
            if (atelierAvant < quantite) {
                throw new IllegalStateException("Stock atelier insuffisant pour retourner la pièce " + pdp.getDesignation()
                        + ". Disponible : " + atelierAvant + ", demandé : " + quantite);
            }
            pdp.setStockMagasin(magasinAvant + quantite);
            pdp.setStockAtelier(Math.max(0.0, atelierAvant - quantite));
            pieceDetacheRepository.save(pdp);

            // Enregistre le mouvement de stock
            pieceMouvementRepository.save(PieceMouvement.builder()
                    .type(TypeMouvement.RETOUR_MAGASIN)
                    .quantite(quantite)
                    .stockMagasinAvant(magasinAvant)
                    .stockAtelierAvant(atelierAvant)
                    .stockMagasinApres(pdp.getStockMagasin())
                    .stockAtelierApres(pdp.getStockAtelier())
                    .stockReelApres(pdp.getQteReelle())
                    .prenom(agentConnecte != null ? agentConnecte.getFirstName() : "")
                    .nom(agentConnecte != null ? agentConnecte.getLastName() : "")
                    .numDocument(bon.getReference())
                    .typeDocument("Bon de sortie")
                    .numeroSerie(pdp.getReference())
                    .immatriculation(bon.getVehicule() != null ? bon.getVehicule().getImmatriculation() : "")
                    .motif("Retour pièce " + pdp.getReference() + " (BS " + bon.getReference() + ")")
                    .piece(pdp)
                    .agent(agentConnecte)
                    .garage(bon.getGarage())
                    .build());
        }

        // Retire la ligne du BS
        bon.getLignesBonDeSortiePieces().remove(ligneARetirer);
        recalculerTotaux(bon);

        // Enregistre l'historique du BS uniquement pour les pièces PDP (PDG et PDS commentés/exclus)
        if (pdp != null) {
            bonDeSortieHistoriqueRepository.save(BonDeSortieHistorique.builder()
                    .bonDeSortie(bon)
                    .piece(piece)
                    .quantite(-quantite)
                    .stockMagasin(pdp.getStockMagasin() != null ? pdp.getStockMagasin() : 0.0)
                    .stockAtelier(pdp.getStockAtelier() != null ? pdp.getStockAtelier() : 0.0)
                    .qteReelle(pdp.getQteReelle() != null ? pdp.getQteReelle() : 0.0)
                    .prenom(agentConnecte != null ? agentConnecte.getFirstName() : "")
                    .nom(agentConnecte != null ? agentConnecte.getLastName() : "")
                    .numBs(bon.getReference())
                    .numeroSerie(piece != null ? piece.getReference() : "")
                    .immatriculation(bon.getVehicule() != null ? bon.getVehicule().getImmatriculation() : "")
                    .designation(piece != null ? piece.getDesignation() : "")
                    .statut("RETOUR")
                    .motif("Retour de la pièce " + (piece != null ? piece.getReference() : "") + " (" + (piece != null ? piece.getDesignation() : "") + ") - Qté: "
                            + (int) quantite)
                    .agent(agentConnecte)
                    .garage(bon.getGarage())
                    .build());
        }

        return bonDeSortieRepository.save(bon);
    }

    @Override
    public List<BonDeSortieHistorique> getHistorique(Long id) {
        return bonDeSortieHistoriqueRepository.findByBonDeSortieIdOrderByDateActionDesc(id);
    }

    @Override
    public Page<BonDeSortieHistorique> getHistorique(Long id, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("dateAction").descending());
        return bonDeSortieHistoriqueRepository.findByBonDeSortieId(id, pageable);
    }

    @Override
    public List<BonDeSortieHistorique> getAllHistorique() {
        return bonDeSortieHistoriqueRepository.findAllByOrderByDateActionDesc();
    }

    @Override
    public Page<BonDeSortieHistorique> getAllHistorique(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("dateAction").descending());
        return bonDeSortieHistoriqueRepository.findAll(pageable);
    }

    @Override
    public List<BonDeSortieHistorique> searchHistorique(String keyword) {
        return bonDeSortieHistoriqueRepository.searchHistorique(keyword);
    }

    @Override
    public Page<BonDeSortieHistorique> searchHistorique(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("dateAction").descending());
        return bonDeSortieHistoriqueRepository.searchHistorique(keyword, pageable);
    }

    @Override
    public BonDeSortie getById(Long id) {
        return bonDeSortieRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Bon de sortie introuvable avec l'id : " + id));
    }

    @Override
    public List<BonDeSortie> getAll() {
        return bonDeSortieRepository.findAll();
    }

    @Override
    public Page<BonDeSortie> getAll(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("date").descending());
        return bonDeSortieRepository.findAll(pageable);
    }

    @Override
    public List<BonDeSortie> getByStatut(StatutBon statut) {
        return bonDeSortieRepository.findByStatutOrderByDateDesc(statut);
    }

    @Override
    public Page<BonDeSortie> getByStatut(StatutBon statut, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("date").descending());
        return bonDeSortieRepository.findByStatut(statut, pageable);
    }

    @Override
    public List<BonDeSortie> getByClient(Long clientId) {
        return bonDeSortieRepository.findByClientIdOrderByDateDesc(clientId);
    }

    @Override
    public Page<BonDeSortie> getByClient(Long clientId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("date").descending());
        return bonDeSortieRepository.findByClientId(clientId, pageable);
    }

    @Override
    public List<BonDeSortie> getByVehicule(Long vehiculeId) {
        return bonDeSortieRepository.findByVehiculeIdOrderByDateDesc(vehiculeId);
    }

    @Override
    public Page<BonDeSortie> getByVehicule(Long vehiculeId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("date").descending());
        return bonDeSortieRepository.findByVehiculeId(vehiculeId, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BonDeSortie> getByOrdreReparation(Long ordreReparationId, int page, int size) {
        return bonDeSortieRepository.findByOrdreReparationIdOrderByDateDesc(ordreReparationId, PageRequest.of(page, size));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BonDeSortie> getByOrdreTravail(Long ordreTravailId, int page, int size) {
        return bonDeSortieRepository.findByOrdreTravailIdOrderByDateDesc(ordreTravailId, PageRequest.of(page, size));
    }

    @Override
    public List<BonDeSortie> search(String keyword) {
        return bonDeSortieRepository.searchBonsDeSortie(keyword);
    }

    @Override
    public Page<BonDeSortie> search(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("date").descending());
        return bonDeSortieRepository.searchBonsDeSortie(keyword, pageable);
    }

    private String genererReference() {
        return documentNumberGeneratorService
                .generateNextNumber(sn.oas.facturation.shared.documentNumber.DocumentType.BS);
    }

    private void validerRequest(BonDeSortieRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Les données du bon de sortie sont obligatoires");
        }
        if (request.clientId() == null) {
            throw new IllegalArgumentException("Le client est obligatoire");
        }
        if (request.vehiculeId() == null) {
            throw new IllegalArgumentException("Le véhicule est obligatoire");
        }
        if (request.lignesPieces() != null && request.lignesPieces().stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("Une ligne pièce ne peut pas être vide");
        }
        if (request.lignesMainDoeuvres() != null && request.lignesMainDoeuvres().stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("Une ligne de main-d'œuvre ne peut pas être vide");
        }
    }

    private void recalculerTotaux(BonDeSortie bon) {
        BigDecimal totalPieces = BigDecimal.ZERO;
        BigDecimal totalMo = BigDecimal.ZERO;

        if (bon.getLignesBonDeSortiePieces() != null) {
            for (LigneBonDeSortiePiece ligne : bon.getLignesBonDeSortiePieces()) {
                if (ligne.getPrix() != null && ligne.getQuantite() != null) {
                    BigDecimal base = BigDecimal.valueOf(ligne.getPrix()).multiply(BigDecimal.valueOf(ligne.getQuantite()));
                    BigDecimal montantLigne;
                    if (ligne.getTauxRemise() != null && ligne.getTauxRemise().compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal remise = base.multiply(ligne.getTauxRemise()).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
                        montantLigne = base.subtract(remise);
                    } else {
                        montantLigne = base;
                    }
                    ligne.setMontantTotal(montantLigne);
                    totalPieces = totalPieces.add(montantLigne);
                }
            }
        }

        if (bon.getLignesBonDeSortieMainDoeuvres() != null) {
            for (LigneBonDeSortieMainDoeuvre ligneMo : bon.getLignesBonDeSortieMainDoeuvres()) {
                if (ligneMo.getTarifHoraire() != null && ligneMo.getNbreHeure() != null) {
                    BigDecimal base = BigDecimal.valueOf(ligneMo.getTarifHoraire()).multiply(BigDecimal.valueOf(ligneMo.getNbreHeure()));
                    BigDecimal montantLigne;
                    if (ligneMo.getTauxRemise() != null && ligneMo.getTauxRemise().compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal remise = base.multiply(ligneMo.getTauxRemise()).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
                        montantLigne = base.subtract(remise);
                    } else {
                        montantLigne = base;
                    }
                    ligneMo.setMontantTotal(montantLigne);
                    totalMo = totalMo.add(montantLigne);
                }
            }
        }

        bon.setMontantTotalPieces(totalPieces);
        bon.setMontantTotalMainDoeuvre(totalMo);
        BigDecimal montantHT = totalPieces.add(totalMo);
        bon.setMontantTotal(montantHT);
        bon.setTvaApplicable(false);
        bon.setMontantTVA(BigDecimal.ZERO);
        bon.setMontantTTC(montantHT);
    }

    BigDecimal tauxRemiseMainDoeuvre(BonDeSortie bon, MainDoeuvre mo, LigneMainDoeuvreRequest request) {
        if (request.proformaLineId() != null) {
            Proforma proforma = proformaLiee(bon);
            if (!proformaValideePourBS(proforma) || proforma.getLignesFacturationMainDoeuvres() == null) {
                throw new IllegalArgumentException("Le proforma source du bon de sortie est introuvable ou non accepté.");
            }
            var source = proforma.getLignesFacturationMainDoeuvres().stream()
                    .filter(l -> request.proformaLineId().equals(l.getId())
                            && l.getMainDoeuvre() != null && mo.getId().equals(l.getMainDoeuvre().getId()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("La main-d’œuvre sélectionnée ne correspond pas à la ligne du proforma."));
            return source.getTauxRemise() == null ? BigDecimal.ZERO : source.getTauxRemise();
        }
        double taux = request.getEffectiveRemise();
        if (!Double.isFinite(taux) || taux < 0 || taux > 100) {
            throw new IllegalArgumentException("La remise doit être comprise entre 0 et 100 %.");
        }
        return BigDecimal.valueOf(taux);
    }

    private Long resoudreLigneProformaSource(BonDeSortie bon, PieceDetache piece, String designation, Long proformaLineId) {
        if (proformaLineId != null) return proformaLineId;
        Proforma proforma = proformaLiee(bon);
        if (proforma == null || proforma.getLignesFacturationPieces() == null) return null;
        List<Long> sources = proforma.getLignesFacturationPieces().stream()
                .filter(ligne -> piece != null
                        ? ligne.getPiece() != null && piece.getId().equals(ligne.getPiece().getId())
                        : designation != null && ligne.getDesignationPds() != null
                            && normaliserDesignation(designation).equals(normaliserDesignation(ligne.getDesignationPds())))
                .map(ligne -> ligne.getId())
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (sources.size() > 1) {
            throw new IllegalArgumentException("Plusieurs lignes source correspondent à cette pièce. Sélectionnez les lignes de l'ordre une par une.");
        }
        return sources.isEmpty() ? null : sources.get(0);
    }

    private String normaliserDesignation(String designation) {
        return designation.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private BigDecimal trouverTauxRemisePieceProforma(BonDeSortie bon, PieceDetache piece, String designation, Long proformaLineId) {
        Proforma proforma = proformaLiee(bon);
        if (proforma != null && proforma.getLignesFacturationPieces() != null) {
            if (proformaLineId != null) {
                for (var lp : proforma.getLignesFacturationPieces()) {
                    if (proformaLineId.equals(lp.getId())) return lp.getTauxRemise() == null ? BigDecimal.ZERO : lp.getTauxRemise();
                }
            }
            for (var lp : proforma.getLignesFacturationPieces()) {
                boolean match = false;
                if (piece != null && lp.getPiece() != null && piece.getId() != null && piece.getId().equals(lp.getPiece().getId())) {
                    match = true;
                } else if (designation != null && (designation.equalsIgnoreCase(lp.getDesignationPds())
                        || (lp.getPiece() != null && designation.equalsIgnoreCase(lp.getPiece().getDesignation())))) {
                    match = true;
                }
                if (match && lp.getTauxRemise() != null) {
                    return lp.getTauxRemise();
                }
            }
        }
        return BigDecimal.ZERO;
    }

    private Double trouverPrixUnitaireProforma(BonDeSortie bon, PieceDetache piece, String designation, Long proformaLineId) {
        Proforma proforma = proformaLiee(bon);
        if (proforma == null || proforma.getLignesFacturationPieces() == null) return null;
        if (proformaLineId != null) {
            return proforma.getLignesFacturationPieces().stream()
                    .filter(ligne -> proformaLineId.equals(ligne.getId())
                            && ligne.getPrix() != null
                            && (piece != null
                                ? ligne.getPiece() != null && piece.getId().equals(ligne.getPiece().getId())
                                : designation != null && ligne.getDesignationPds() != null
                                    && designation.trim().equalsIgnoreCase(ligne.getDesignationPds().trim())))
                    .map(ligne -> ligne.getPrix().doubleValue())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("La ligne pièce sélectionnée ne correspond pas à l'ordre de travail."));
        }
        if (!proformaValideePourBS(proforma) || proforma.getLignesFacturationPieces() == null) {
            return null;
        }
        for (var ligne : proforma.getLignesFacturationPieces()) {
            if (piece != null && ligne.getPiece() != null
                    && piece.getId() != null && piece.getId().equals(ligne.getPiece().getId())
                    && ligne.getPrix() != null) {
                return ligne.getPrix().doubleValue();
            }
        }
        return null;
    }

    private void validerLigneProformaSource(BonDeSortie bon, PieceDetache piece, String designation, Long proformaLineId) {
        if (proformaLineId == null) return;
        Proforma proforma = proformaLiee(bon);
        boolean sourceValide = proformaValideePourBS(proforma) && proforma.getLignesFacturationPieces() != null
                && proforma.getLignesFacturationPieces().stream().anyMatch(l -> proformaLineId.equals(l.getId())
                        && (piece != null
                            ? l.getPiece() != null && piece.getId().equals(l.getPiece().getId())
                            : designation != null && l.getDesignationPds() != null
                                && designation.trim().equalsIgnoreCase(l.getDesignationPds().trim())));
        if (!sourceValide) throw new IllegalArgumentException("La ligne pièce source ne correspond pas au proforma de cet ordre.");
    }

    private boolean proformaValideePourBS(Proforma proforma) {
        if (proforma == null || proforma.getStatut() == null) return false;
        return proforma.getStatut() == sn.oas.facturation.features.facturation.data.enums.StatutFacturation.ACCEPTE
                || proforma.getStatut() == sn.oas.facturation.features.facturation.data.enums.StatutFacturation.PAYEE
                || proforma.getStatut() == sn.oas.facturation.features.facturation.data.enums.StatutFacturation.PARTIELLEMENT_PAYEE
                || proforma.getStatut() == sn.oas.facturation.features.facturation.data.enums.StatutFacturation.CONVERTIE;
    }

    private Proforma proformaLiee(BonDeSortie bon) {
        if (bon.getProforma() != null) return bon.getProforma();
        if (bon.getOrdreReparation() != null && bon.getOrdreReparation().getProforma() != null) return bon.getOrdreReparation().getProforma();
        if (bon.getOrdreTravail() != null) return bon.getOrdreTravail().getProforma();
        return null;
    }

    private PDP resolvePDP(PieceDetache piece) {
        if (piece == null) return null;
        PieceDetache unproxied = (PieceDetache) org.hibernate.Hibernate.unproxy(piece);
        if (unproxied instanceof PDP pdp) {
            return pdp;
        }
        if (piece.getId() != null) {
            return pieceDetacheRepository.findById(piece.getId())
                    .map(p -> (PieceDetache) org.hibernate.Hibernate.unproxy(p))
                    .filter(PDP.class::isInstance)
                    .map(PDP.class::cast)
                    .orElse(null);
        }
        return null;
    }

    private PDP getPDP(Long pieceId) {
        PieceDetache piece = pieceDetacheRepository.findById(pieceId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Pièce introuvable avec l'id : " + pieceId));
        piece = (PieceDetache) org.hibernate.Hibernate.unproxy(piece);
        if (!(piece instanceof PDP pdp)) {
            throw new IllegalArgumentException("La pièce id=" + pieceId + " n'est pas une PDP");
        }
        return pdp;
    }

    private Client getClient(Long clientId) {
        User user = userRepository.findById(clientId)
                .orElseThrow(() -> new RuntimeException("Client introuvable avec l'id : " + clientId));
        if (!(user instanceof Client client)) {
            throw new IllegalArgumentException("L'utilisateur id=" + clientId + " n'est pas un client");
        }
        return client;
    }

    private Vehicule getVehicule(Long vehiculeId) {
        return vehiculeRepository.findById(vehiculeId)
                .orElseThrow(() -> new RuntimeException("Véhicule introuvable avec l'id : " + vehiculeId));
    }

    private Agent getAgentConnecte() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        User user = userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new RuntimeException("Utilisateur connecté introuvable"));
        if (!(user instanceof Agent agent)) {
            throw new IllegalStateException("Cette opération requiert un compte Agent");
        }
        return agent;
    }

    private record PdsRequestKey(String designation, Integer prix, Long proformaLineId) {}

    private List<LignePieceRequest> consoliderPdsIdentiques(List<LignePieceRequest> lignes) {
        List<LignePieceRequest> resultat = new ArrayList<>();
        Map<PdsRequestKey, Integer> indexParCle = new LinkedHashMap<>();
        for (LignePieceRequest ligne : lignes) {
            if (ligne.pieceId() != null
                    || !"PDS".equalsIgnoreCase(ligne.type() == null ? "" : ligne.type().trim())
                    || ligne.designation() == null || ligne.designation().isBlank()) {
                resultat.add(ligne);
                continue;
            }
            if (ligne.quantite() == null || ligne.quantite() <= 0) {
                throw new IllegalArgumentException("La quantité doit être supérieure à zéro");
            }
            String designation = ligne.designation().trim().replaceAll("\\s+", " ");
            int prix = (int) Math.round(ligne.getEffectivePrix() == null ? 0 : ligne.getEffectivePrix());
            PdsRequestKey cle = new PdsRequestKey(designation.toLowerCase(Locale.ROOT), prix, ligne.proformaLineId());
            Integer index = indexParCle.get(cle);
            if (index == null) {
                indexParCle.put(cle, resultat.size());
                resultat.add(new LignePieceRequest(null, ligne.quantite(), (double) prix, (double) prix,
                        ligne.getEffectiveRemise(), "PDS", designation, ligne.proformaLineId(), ligne.dateHeureSaisie()));
            } else {
                LignePieceRequest existante = resultat.get(index);
                resultat.set(index, new LignePieceRequest(null, (existante.quantite() == null ? 0 : existante.quantite()) + ligne.quantite(),
                        existante.getEffectivePrix(), existante.prixUnitaire(), existante.getEffectiveRemise(), "PDS",
                        existante.designation(), existante.proformaLineId(), existante.dateHeureSaisie()));
            }
        }
        return resultat;
    }

    private String formatQuantite(Double val) {
        if (val == null) return "0";
        if (val == Math.floor(val) && !Double.isInfinite(val)) {
            return String.valueOf(val.longValue());
        }
        return String.valueOf(val);
    }

}
