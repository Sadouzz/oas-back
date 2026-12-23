package sn.oas.facturation.features.proforma.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import io.jsonwebtoken.Claims;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import sn.oas.facturation.features.user.service.GarageAccess;
import sn.oas.facturation.features.pdfGenerator.service.HtmlToPdfService;
import sn.oas.facturation.features.pdfGenerator.service.ProformaGenerator;
import sn.oas.facturation.features.auth.service.AuthService;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.repository.ClientRepository;
import sn.oas.facturation.features.client.service.PolitiqueFinanciereClientService;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.facturation.dto.LigneFacturationMainDoeuvreRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationPieceRequest;
import sn.oas.facturation.features.facture.data.entity.Facture;
import sn.oas.facturation.features.facture.data.enums.StatutPaiement;
import sn.oas.facturation.features.facture.repository.FactureRepository;
import sn.oas.facturation.features.facture.service.FactureService;
import sn.oas.facturation.features.facturation.data.enums.StatutFacturation;
import sn.oas.facturation.features.main_doeuvre.data.entity.MainDoeuvre;
import sn.oas.facturation.features.main_doeuvre.repository.MainDoeuvreRepository;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.data.entity.PieceDetache;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.service.CataloguePiecePricingPolicy;
import sn.oas.facturation.features.proforma.data.entity.Proforma;
import sn.oas.facturation.features.proforma.dto.ProformaCreateRequest;
import sn.oas.facturation.features.proforma.dto.ProformaUpdateRequest;
import sn.oas.facturation.features.proforma.dto.ProformaEmailSendResponse;
import sn.oas.facturation.features.proforma.dto.ProformaEmailDecisionInfoResponse;
import sn.oas.facturation.features.proforma.dto.ProformaEmailDecisionResponse;
import sn.oas.facturation.features.proforma.repository.ProformaRepository;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.features.vehicule.repository.VehiculeRepository;
import sn.oas.facturation.features.ordreReparation.data.entity.OrdreReparation;
import sn.oas.facturation.features.ordreReparation.repository.OrdreReparationRepository;
import sn.oas.facturation.features.ordreReparation.data.enums.StatutOrdreReparation;
import sn.oas.facturation.features.notification.service.AgentNotificationService;
import sn.oas.facturation.security.JwtUtil;
import sn.oas.facturation.features.notification.service.EmailService;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProformaServiceImpl implements ProformaService {

    private final ProformaRepository proformaRepository;
    private final FactureRepository factureRepository;
    private final FactureService factureService;
    private final ClientRepository clientRepository;
    private final PolitiqueFinanciereClientService politiqueFinanciereClientService;
    private final VehiculeRepository vehiculeRepository;
    private final PieceDetacheRepository pieceDetacheRepository;
    private final MainDoeuvreRepository mainDoeuvreRepository;
    private final OrdreReparationRepository ordreReparationRepository;
    private final AuthService authService;
    private final AgentNotificationService agentNotificationService;
    private final DocumentNumberGeneratorService documentNumberGeneratorService;
    private final EmailService emailService;
    private final sn.oas.facturation.features.notification.service.ClientEmailTemplateService clientEmailTemplateService;
    private final sn.oas.facturation.features.notification.service.MailDeliveryAsyncService mailDeliveryAsyncService;
    private final sn.oas.facturation.features.notification.service.NotificationService notificationService;
    private final ProformaGenerator proformaGenerator;
    private final sn.oas.facturation.features.fiscal.service.FiscalConfigurationService fiscalConfigurationService;
    private final CataloguePiecePricingPolicy cataloguePiecePricingPolicy;
    private final JwtUtil jwtUtil;
    @Value("${app.frontend-url:http://localhost:4200}")
    private String frontendUrl;
    @Override
    @Transactional
    public Proforma create(ProformaCreateRequest request) {
        log.info("Création d'un nouveau proforma");

        Client client = clientRepository.findById(request.getClientId())
                .orElseThrow(() -> new IllegalArgumentException("Client non trouvé avec l'id : " + request.getClientId()));

        Vehicule vehicule;
        if (request.getVehiculeId() != null) {
            vehicule = vehiculeRepository.findById(request.getVehiculeId())
                    .orElseThrow(() -> new IllegalArgumentException("Véhicule non trouvé avec l'id : " + request.getVehiculeId()));

            if (!vehicule.getClient().getId().equals(client.getId())) {
                throw new IllegalArgumentException("Le véhicule sélectionné n'appartient pas au client sélectionné.");
            }
            if (!vehicule.isActif()) {
                throw new IllegalArgumentException("Ce véhicule est en attente d'activation par un agent.");
            }

            // Contrôle kilométrage
            Double currentMileage = vehicule.getKilometrage();
            if (request.getKilometrage() == null || request.getKilometrage() < 0) {
                throw new IllegalArgumentException("Le kilométrage est obligatoire et doit être positif.");
            }
            if (request.getKilometrage() < currentMileage) {
                throw new IllegalArgumentException("Le nouveau kilométrage (" + request.getKilometrage() + 
                        ") ne peut pas être inférieur au kilométrage actuel du véhicule (" + currentMileage + ").");
            }

            vehicule.setKilometrage(request.getKilometrage());
            vehiculeRepository.save(vehicule);
        } else {
            // Création d'un nouveau véhicule pour ce client
            if (request.getImmatriculation() == null || request.getImmatriculation().trim().isEmpty()) {
                throw new IllegalArgumentException("Le numéro d'immatriculation est obligatoire pour ajouter un nouveau véhicule.");
            }
            if (request.getMarque() == null || request.getMarque().trim().isEmpty()) {
                throw new IllegalArgumentException("La marque est obligatoire pour ajouter un nouveau véhicule.");
            }
            if (request.getModele() == null || request.getModele().trim().isEmpty()) {
                throw new IllegalArgumentException("Le modèle est obligatoire pour ajouter un nouveau véhicule.");
            }
            if (request.getAnnee() == null) {
                throw new IllegalArgumentException("L'année est obligatoire pour ajouter un nouveau véhicule.");
            }
            int currentYear = java.time.Year.now().getValue();
            if (request.getAnnee() < 1900 || request.getAnnee() > currentYear + 1) {
                throw new IllegalArgumentException("L'année du véhicule doit être comprise entre 1900 et " + (currentYear + 1) + ".");
            }
            if (vehiculeRepository.existsByImmatriculation(request.getImmatriculation())) {
                throw new IllegalArgumentException("Immatriculation déjà existante : " + request.getImmatriculation());
            }
            if (request.getKilometrage() == null || request.getKilometrage() < 0) {
                throw new IllegalArgumentException("Le kilométrage est obligatoire et doit être positif.");
            }

            vehicule = Vehicule.builder()
                    .immatriculation(request.getImmatriculation())
                    .marque(request.getMarque())
                    .modele(request.getModele())
                    .annee(request.getAnnee())
                    .numeroChassis(request.getNumeroChassis())
                    .kilometrage(request.getKilometrage())
                    .client(client)
                    .build();
            vehicule = vehiculeRepository.save(vehicule);
        }

        // Contrôle présence d'au moins une ligne
        boolean hasPieces = request.getLignesPieces() != null && !request.getLignesPieces().isEmpty();
        boolean hasMainDoeuvres = request.getLignesMainDoeuvres() != null && !request.getLignesMainDoeuvres().isEmpty();
        List<LigneFacturationPieceRequest> lignesPiecesDemandees = request.getLignesPieces() == null
                ? List.of() : consoliderPdsIdentiques(request.getLignesPieces());
        if (!hasPieces && !hasMainDoeuvres) {
            throw new IllegalArgumentException("Le proforma doit contenir au moins une pièce détachée ou une main d'œuvre.");
        }

        // Contrôle des lignes
        if (hasPieces) {
            for (LigneFacturationPieceRequest p : lignesPiecesDemandees) {
                if (p.getQuantite() == null || p.getQuantite() <= 0) {
                    throw new IllegalArgumentException("La quantité de chaque pièce doit être supérieure à 0.");
                }
                if (p.getPrix() != null && p.getPrix() < 0) {
                    throw new IllegalArgumentException("Le prix de chaque pièce doit être positif ou nul.");
                }
            }
        }
        if (hasMainDoeuvres) {
            for (LigneFacturationMainDoeuvreRequest m : request.getLignesMainDoeuvres()) {
                if (m.getNbreHeure() == null || m.getNbreHeure() <= 0) {
                    throw new IllegalArgumentException("Le nombre d'heures de main d'œuvre doit être supérieur à 0.");
                }
                if (m.getTarifHoraire() == null || m.getTarifHoraire() < 0) {
                    throw new IllegalArgumentException("Le tarif horaire de main d'œuvre doit être positif ou nul.");
                }
            }
        }

        BigDecimal montantPiecesNet = BigDecimal.ZERO;
        BigDecimal montantMoNet = BigDecimal.ZERO;
        List<LigneFacturationPiece> lignesPieces = new ArrayList<>();
        List<LigneFacturationMainDoeuvre> lignesMainDoeuvres = new ArrayList<>();
        java.util.Set<Long> lignesPieceOrConsommees = new java.util.HashSet<>();
        java.util.Set<Long> lignesMoOrConsommees = new java.util.HashSet<>();

        OrdreReparation ordreReparation = null;
        if (request.getOrdreReparationId() != null) {
            ordreReparation = ordreReparationRepository.findById(request.getOrdreReparationId())
                    .map(GarageAccess::inCurrentGarage)
                    .orElseThrow(() -> new IllegalArgumentException("Fiche Atelier non trouvée avec l'id : " + request.getOrdreReparationId()));
            Client proprietaireOrdre = ordreReparation.getClient() != null ? ordreReparation.getClient()
                    : ordreReparation.getVehicule() == null ? null : ordreReparation.getVehicule().getClient();
            if (proprietaireOrdre != null && !proprietaireOrdre.getId().equals(client.getId()))
                throw new IllegalArgumentException("La fiche atelier sélectionnée n'appartient pas au client sélectionné.");
            if (vehicule == null) vehicule = ordreReparation.getVehicule();
            if (vehicule != null && vehicule.getClient() != null && !vehicule.getClient().getId().equals(client.getId()))
                throw new IllegalArgumentException("Le véhicule de la fiche atelier n'appartient pas au client sélectionné.");
        }

        Proforma proforma = Proforma.builder()
                .numero(documentNumberGeneratorService.generateNextNumber(sn.oas.facturation.shared.documentNumber.DocumentType.PF))
                .dateCreation(LocalDateTime.now())
                .dateModification(LocalDateTime.now())
                .agent(authService.getAgentConnecte())
                .client(client)
                .vehicule(vehicule)
                .ordreReparation(ordreReparation)
                .kilometrage(request.getKilometrage())
                .remarque(request.getRemarque())
                // .numeroBonDeCommande(request.getNumeroBonDeCommande())
                .montantHT(BigDecimal.ZERO)
                .montantTVA(BigDecimal.ZERO)
                .montantTTC(BigDecimal.ZERO)
                .montantTimbre(BigDecimal.ZERO)
                // .montantAutre(BigDecimal.ZERO)
                .montantTotal(BigDecimal.ZERO)
                .lignesFacturationPieces(lignesPieces)
                .lignesFacturationMainDoeuvres(lignesMainDoeuvres)
                .build();

        if (hasPieces) {
            for (LigneFacturationPieceRequest p : lignesPiecesDemandees) {
                PieceDetache pieceUnproxied = null;
                Integer prix = p.getPrix();

                if (Boolean.TRUE.equals(p.getIsCustom())) {
                    if (prix == null) prix = 0;
                } else {
                    PieceDetache piece = pieceDetacheRepository.findById(p.getPieceId())
                            .map(GarageAccess::inCurrentGarage)
                    .orElseThrow(() -> new RuntimeException("Pièce non trouvée"));
                    pieceUnproxied = (PieceDetache) org.hibernate.Hibernate.unproxy(piece);
                    prix = (int) Math.round(cataloguePiecePricingPolicy.resolveForDocument(
                            pieceUnproxied, prix == null ? null : prix.doubleValue()));
                }
                
                LigneFacturationPiece ligne = LigneFacturationPiece.builder()
                        .facturation(proforma)
                        .piece(pieceUnproxied)
                        .isCustom(Boolean.TRUE.equals(p.getIsCustom()))
                        .designationPds(p.getDesignationPds())
                        .quantite(p.getQuantite())
                        .prix(prix)
                        .tauxRemise(tauxRemisePieceDepuisOrdre(ordreReparation, p, lignesPieceOrConsommees))
                        .build();
                lignesPieces.add(ligne);
                montantPiecesNet = montantPiecesNet.add(montantNet(BigDecimal.valueOf((long) p.getQuantite() * prix), ligne.getTauxRemise()));
            }
        }

        if (hasMainDoeuvres) {
            for (LigneFacturationMainDoeuvreRequest ligneReq : request.getLignesMainDoeuvres()) {
                MainDoeuvre mainDoeuvre = mainDoeuvreRepository.findById(ligneReq.getMainDoeuvreId())
                        .orElseThrow(() -> new IllegalArgumentException("Main d'œuvre non trouvée avec l'id : " + ligneReq.getMainDoeuvreId()));

                LigneFacturationMainDoeuvre ligne = LigneFacturationMainDoeuvre.builder()
                        .facturation(proforma)
                        .mainDoeuvre(mainDoeuvre)
                        .nbreHeure(ligneReq.getNbreHeure())
                        .tarifHoraire(ligneReq.getTarifHoraire())
                        .tauxRemise(tauxRemiseMoDepuisOrdre(ordreReparation, ligneReq, lignesMoOrConsommees))
                        .build();
                lignesMainDoeuvres.add(ligne);
                montantMoNet = montantMoNet.add(montantNet(BigDecimal.valueOf((long) ligneReq.getNbreHeure() * ligneReq.getTarifHoraire()), ligne.getTauxRemise()));
            }
        }

        int tauxRemise = tauxRemiseApplicable(client);
        BigDecimal montantRemise = montantPiecesNet.multiply(BigDecimal.valueOf(tauxRemise))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal montantHT = montantPiecesNet.subtract(montantRemise).add(montantMoNet);
        proforma.setTauxRemiseClient(BigDecimal.valueOf(tauxRemise));
        proforma.setMontantRemiseClient(montantRemise);
        proforma.setMontantHT(montantHT);
        var fiscal = fiscalConfigurationService.getCurrent();
        boolean appliquerTVA = request.getAppliquerTVA() == null || request.getAppliquerTVA();
        proforma.setTvaApplicable(appliquerTVA);
        BigDecimal tva = appliquerTVA
                ? fiscalConfigurationService.calculateRate(montantHT, fiscal.getTvaRate()) : BigDecimal.ZERO;
        proforma.setMontantTVA(tva);
        BigDecimal timbreFiscalRate = fiscal.getTimbreFiscalRate();
        proforma.setTimbreFiscalRate(timbreFiscalRate);
        BigDecimal timbre = BigDecimal.ZERO;
        proforma.setMontantTimbre(timbre);
        BigDecimal montantTTC = montantHT.add(tva);
        proforma.setMontantTTC(montantTTC);
        proforma.setMontantTotal(montantTTC);

        proforma.setAvertissementsFinanciers(politiqueFinanciereClientService.avertissementsProforma(client, proforma.getMontantTotal()));

        Proforma saved = proformaRepository.save(proforma);

        if (ordreReparation != null) {
            verifierDiagnosticTermineAvantProgression(ordreReparation);
            ordreReparation.setStatut(StatutOrdreReparation.PROFORMA);
            ordreReparationRepository.save(ordreReparation);
        }

        agentNotificationService.notifyRoleInGarage(Role.AGENT, saved.getGarage(),
            "Nouveau Proforma", 
            "Le proforma " + saved.getNumero() + " a été généré et est en attente.");

        if (ordreReparation != null) {
            saved = validerEnvoi(saved.getId());
        }

        return saved;
    }

    @Override
    @Transactional
    public Proforma update(Long id, ProformaUpdateRequest request) {
        log.info("Mise à jour du proforma id: {}", id);
        Proforma proforma = proformaRepository.findByIdForFactureConversion(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new IllegalArgumentException("Proforma non trouvé avec l'id : " + id));
        if (proforma.getStatut() == StatutFacturation.CONVERTIE) {
            throw new sn.oas.facturation.shared.exception.ResourceAlreadyExistsException(
                    "Un proforma converti en facture ne peut plus être modifié.");
        }
        if (proforma.getStatut() == StatutFacturation.PAYEE
                || proforma.getStatut() == StatutFacturation.PARTIELLEMENT_PAYEE) {
            throw new sn.oas.facturation.shared.exception.ResourceAlreadyExistsException(
                    "Un proforma déjà réglé ne peut plus être modifié.");
        }

        Vehicule vehicule = null;
        if (proforma.getVehicule() != null) vehicule = proforma.getVehicule();
        else if (proforma.getOrdreReparation() != null) vehicule = proforma.getOrdreReparation().getVehicule();
        
        if (vehicule != null) {
            if (!vehicule.isActif()) {
                throw new IllegalArgumentException("Ce véhicule est en attente d'activation par un agent.");
            }
            if (request.getImmatriculation() != null) vehicule.setImmatriculation(request.getImmatriculation());
            if (request.getMarque() != null) vehicule.setMarque(request.getMarque());
            if (request.getModele() != null) vehicule.setModele(request.getModele());
            if (request.getNumeroChassis() != null) vehicule.setNumeroChassis(request.getNumeroChassis());
        }

        if (request.getAnnee() != null) {
            int currentYear = java.time.Year.now().getValue();
            if (request.getAnnee() < 1900 || request.getAnnee() > currentYear + 1) {
                throw new IllegalArgumentException("L'année du véhicule doit être comprise entre 1900 et " + (currentYear + 1) + ".");
            }
            vehicule.setAnnee(request.getAnnee());
        }

        if (request.getKilometrage() != null) {
            if (request.getKilometrage() < 0) {
                throw new IllegalArgumentException("Le kilométrage doit être positif.");
            }
            if (request.getKilometrage() < vehicule.getKilometrage()) {
                throw new IllegalArgumentException("Le nouveau kilométrage (" + request.getKilometrage() + 
                        ") ne peut pas être inférieur au kilométrage actuel du véhicule (" + vehicule.getKilometrage() + ").");
            }
            vehicule.setKilometrage(request.getKilometrage());
            proforma.setKilometrage(request.getKilometrage());
        }

        if (vehicule != null) vehiculeRepository.save(vehicule);

        // if (request.getNumeroBonDeCommande() != null) proforma.setNumeroBonDeCommande(request.getNumeroBonDeCommande());
        if (request.getRemarque() != null) proforma.setRemarque(request.getRemarque());

        if (request.getLignesPieces() != null || request.getLignesMainDoeuvres() != null) {
            boolean hasPieces = request.getLignesPieces() != null ? !request.getLignesPieces().isEmpty() : !proforma.getLignesFacturationPieces().isEmpty();
            boolean hasMainDoeuvres = request.getLignesMainDoeuvres() != null ? !request.getLignesMainDoeuvres().isEmpty() : !proforma.getLignesFacturationMainDoeuvres().isEmpty();
            if (!hasPieces && !hasMainDoeuvres) {
                throw new IllegalArgumentException("Le proforma doit contenir au moins une pièce détachée ou une main d'œuvre.");
            }

            if (request.getLignesPieces() != null) {
                java.util.Map<Long, LocalDateTime> datesPiecesExistantes = new java.util.HashMap<>();
                proforma.getLignesFacturationPieces().stream().filter(l -> l.getId() != null)
                        .forEach(l -> datesPiecesExistantes.put(l.getId(), l.getDateHeureSaisie()));
                java.util.Set<Long> lignesPieceOrConsommees = new java.util.HashSet<>();
                boolean conserverPrixHistorique = proforma.getStatut() == StatutFacturation.ACCEPTE
                        || proforma.getStatut() == StatutFacturation.PAYEE
                        || proforma.getStatut() == StatutFacturation.PARTIELLEMENT_PAYEE;
                java.util.Map<Long, java.util.ArrayDeque<Integer>> prixHistoriquesParPiece = new java.util.HashMap<>();
                if (conserverPrixHistorique && proforma.getLignesFacturationPieces() != null) {
                    for (LigneFacturationPiece ancienneLigne : proforma.getLignesFacturationPieces()) {
                        if (ancienneLigne.getPiece() != null && ancienneLigne.getPrix() != null) {
                            prixHistoriquesParPiece.computeIfAbsent(ancienneLigne.getPiece().getId(), ignored -> new java.util.ArrayDeque<>())
                                    .addLast(ancienneLigne.getPrix());
                        }
                    }
                }
                proforma.getLignesFacturationPieces().clear();
                List<LigneFacturationPieceRequest> lignesPiecesDemandees = conserverPrixHistorique
                        ? request.getLignesPieces() : consoliderPdsIdentiques(request.getLignesPieces());
                for (LigneFacturationPieceRequest lReq : lignesPiecesDemandees) {
                    if (lReq.getQuantite() == null || lReq.getQuantite() <= 0) {
                        throw new IllegalArgumentException("La quantité de chaque pièce doit être supérieure à 0.");
                    }
                    if (lReq.getPrix() != null && lReq.getPrix() < 0) {
                        throw new IllegalArgumentException("Le prix de chaque pièce doit être positif ou nul.");
                    }
                    
                    PieceDetache pieceUnproxied = null;
                    Integer prix = lReq.getPrix();
                    
                    if (Boolean.TRUE.equals(lReq.getIsCustom())) {
                        if (prix == null) prix = 0;
                    } else {
                        PieceDetache piece = pieceDetacheRepository.findById(lReq.getPieceId())
                                .map(GarageAccess::inCurrentGarage)
                    .orElseThrow(() -> new RuntimeException("Pièce non trouvée"));
                        pieceUnproxied = (PieceDetache) org.hibernate.Hibernate.unproxy(piece);
                        java.util.ArrayDeque<Integer> prixHistoriqueQueue = conserverPrixHistorique
                                ? prixHistoriquesParPiece.get(pieceUnproxied.getId()) : null;
                        Integer prixHistorique = prixHistoriqueQueue == null ? null : prixHistoriqueQueue.pollFirst();
                        prix = prixHistorique != null ? prixHistorique
                                : (int) Math.round(cataloguePiecePricingPolicy.resolveForDocument(
                                        pieceUnproxied, prix == null ? null : prix.doubleValue()));
                    }

                    proforma.getLignesFacturationPieces().add(LigneFacturationPiece.builder()
                            .facturation(proforma)
                            .piece(pieceUnproxied)
                            .isCustom(Boolean.TRUE.equals(lReq.getIsCustom()))
                            .designationPds(lReq.getDesignationPds())
                            .quantite(lReq.getQuantite())
                            .prix(prix)
                            .tauxRemise(tauxRemisePieceDepuisOrdre(proforma.getOrdreReparation(), lReq, lignesPieceOrConsommees))
                            .dateHeureSaisie(lReq.getId() != null ? datesPiecesExistantes.get(lReq.getId()) : null)
                            .dateHeureSaisieHistoriqueInconnue(lReq.getId() != null && datesPiecesExistantes.containsKey(lReq.getId()) && datesPiecesExistantes.get(lReq.getId()) == null)
                            .build());
                }
            }

            if (request.getLignesMainDoeuvres() != null) {
                java.util.Map<Long, LocalDateTime> datesMoExistantes = new java.util.HashMap<>();
                proforma.getLignesFacturationMainDoeuvres().stream().filter(l -> l.getId() != null)
                        .forEach(l -> datesMoExistantes.put(l.getId(), l.getDateHeureSaisie()));
                java.util.Set<Long> lignesMoOrConsommees = new java.util.HashSet<>();
                proforma.getLignesFacturationMainDoeuvres().clear();
                for (LigneFacturationMainDoeuvreRequest lReq : request.getLignesMainDoeuvres()) {
                    if (lReq.getNbreHeure() == null || lReq.getNbreHeure() <= 0) {
                        throw new IllegalArgumentException("Le nombre d'heures doit être supérieur à 0.");
                    }
                    if (lReq.getTarifHoraire() == null || lReq.getTarifHoraire() < 0) {
                        throw new IllegalArgumentException("Le tarif horaire doit être positif ou nul.");
                    }
                    MainDoeuvre mainDoeuvre = mainDoeuvreRepository.findById(lReq.getMainDoeuvreId())
                            .orElseThrow(() -> new IllegalArgumentException("Main d'œuvre non trouvée avec l'id : " + lReq.getMainDoeuvreId()));
                    proforma.getLignesFacturationMainDoeuvres().add(LigneFacturationMainDoeuvre.builder()
                            .facturation(proforma)
                            .mainDoeuvre(mainDoeuvre)
                            .nbreHeure(lReq.getNbreHeure())
                            .tarifHoraire(lReq.getTarifHoraire())
                            .tauxRemise(tauxRemiseMoDepuisOrdre(proforma.getOrdreReparation(), lReq, lignesMoOrConsommees))
                            .dateHeureSaisie(lReq.getId() != null ? datesMoExistantes.get(lReq.getId()) : null)
                            .dateHeureSaisieHistoriqueInconnue(lReq.getId() != null && datesMoExistantes.containsKey(lReq.getId()) && datesMoExistantes.get(lReq.getId()) == null)
                            .build());
                }
            }
        }

        BigDecimal montantPiecesNet = BigDecimal.ZERO;
        BigDecimal montantMoNet = BigDecimal.ZERO;
        for (LigneFacturationPiece lp : proforma.getLignesFacturationPieces()) {
            montantPiecesNet = montantPiecesNet.add(montantNet(BigDecimal.valueOf((long) lp.getQuantite() * lp.getPrix()), lp.getTauxRemise()));
        }
        for (LigneFacturationMainDoeuvre lm : proforma.getLignesFacturationMainDoeuvres()) {
            montantMoNet = montantMoNet.add(montantNet(BigDecimal.valueOf((long) lm.getNbreHeure() * lm.getTarifHoraire()), lm.getTauxRemise()));
        }
        Client clientPourTarif = proforma.getClient();
        if (clientPourTarif == null && proforma.getOrdreReparation() != null) {
            clientPourTarif = proforma.getOrdreReparation().getClient() != null ? proforma.getOrdreReparation().getClient()
                    : proforma.getOrdreReparation().getVehicule() == null ? null : proforma.getOrdreReparation().getVehicule().getClient();
        }
        int tauxRemise = tauxRemiseApplicable(clientPourTarif);
        BigDecimal montantRemise = montantPiecesNet.multiply(BigDecimal.valueOf(tauxRemise)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal montantHT = montantPiecesNet.subtract(montantRemise).add(montantMoNet);
        proforma.setTauxRemiseClient(BigDecimal.valueOf(tauxRemise));
        proforma.setMontantRemiseClient(montantRemise);
        proforma.setMontantHT(montantHT);

        boolean appliquerTVA = request.getAppliquerTVA() != null ? request.getAppliquerTVA()
                : proforma.getTvaApplicable() != null ? proforma.getTvaApplicable()
                : proforma.getMontantTVA() != null && proforma.getMontantTVA().signum() > 0;
        proforma.setTvaApplicable(appliquerTVA);
        Double tvaRate = request.getTvaRate() != null ? request.getTvaRate()
                : fiscalConfigurationService.getCurrent().getTvaRate().doubleValue();
        BigDecimal rateBD = BigDecimal.valueOf(tvaRate).divide(BigDecimal.valueOf(100));
        BigDecimal tva = appliquerTVA ? montantHT.multiply(rateBD).setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        proforma.setMontantTVA(tva);

        if (proforma.getTimbreFiscalRate() == null) {
            proforma.setTimbreFiscalRate(fiscalConfigurationService.getCurrent().getTimbreFiscalRate());
        }
        proforma.setMontantTimbre(BigDecimal.ZERO);
        // if (request.getMontantAutre() != null) proforma.setMontantAutre(request.getMontantAutre());

        BigDecimal autre = request.getMontantAutre() != null ? request.getMontantAutre() : BigDecimal.ZERO;
        BigDecimal montantTTC = montantHT.add(tva);
        proforma.setMontantTTC(montantTTC);
        proforma.setMontantTotal(montantTTC.add(autre));
        proforma.setAvertissementsFinanciers(politiqueFinanciereClientService.avertissementsProforma(
                clientPourTarif, proforma.getMontantTotal()));
        // Toute modification invalide l'accord précédent : le client doit recevoir et valider la nouvelle version.
        proforma.setStatut(StatutFacturation.EN_ATTENTE);
        proforma.setVisibleClient(false);
        proforma.setEmailDecisionTokenIssuedAtMillis(null);
        proforma.setDateModification(LocalDateTime.now());

        return proformaRepository.save(proforma);
    }

    @Override
    @Transactional(readOnly = true)
    public Proforma getById(Long id) {
        return proformaRepository.findById(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Proforma> getAll(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, org.springframework.data.domain.Sort.by("id").descending());
        return proformaRepository.findAll(pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Proforma> getAll() {
        return proformaRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Proforma> search(String keyword) {
        return proformaRepository.searchProformas(keyword);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Proforma> search(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, org.springframework.data.domain.Sort.by("id").descending());
        return proformaRepository.searchProformas(keyword, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Proforma getByOrdreReparationId(Long ordreReparationId) {
        return proformaRepository.findByOrdreReparationId(ordreReparationId)
                .map(GarageAccess::inCurrentGarage)
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Proforma> getRecentProformas() {
        return proformaRepository.findTop5ByOrderByDateCreationDesc();
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Proforma proforma = proformaRepository.findByIdForFactureConversion(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));
        if (proforma.getStatut() == StatutFacturation.CONVERTIE
                || factureRepository.findFirstByProformaId(id).isPresent()) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Un proforma converti en facture ne peut pas être supprimé.");
        }
        proformaRepository.delete(proforma);
    }

    @Override
    @Transactional
    public Proforma valider(Long id) {
        log.info("Validation du proforma id: {}", id);
        Proforma initial = proformaRepository.findById(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));
        OrdreReparation ordreReparation = initial.getOrdreReparation() == null ? null
                : ordreReparationRepository.findByIdForFacturation(initial.getOrdreReparation().getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Ordre de réparation introuvable pour ce proforma."));
        Proforma proforma = proformaRepository.findByIdForFactureConversion(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));
        if (proforma.getStatut() == StatutFacturation.CONVERTIE) {
            throw new sn.oas.facturation.shared.exception.BadRequestException("Ce proforma est déjà converti en facture.");
        }

        proforma.setStatut(StatutFacturation.ACCEPTE);
        
        if (ordreReparation != null) {
            verifierDiagnosticTermineAvantProgression(ordreReparation);
        }

        return proformaRepository.save(proforma);
    }

    @Override
    @Transactional
    public Proforma validerEnvoi(Long id) {
        log.info("Validation et envoi au client du proforma id: {}", id);
        Proforma proforma = proformaRepository.findByIdForFactureConversion(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));
        if (proforma.getStatut() == StatutFacturation.CONVERTIE) {
            throw new sn.oas.facturation.shared.exception.BadRequestException("Ce proforma est déjà converti en facture.");
        }

        boolean firstClientPublication = !Boolean.TRUE.equals(proforma.getVisibleClient());
        proforma.setVisibleClient(true);
        Proforma saved = proformaRepository.save(proforma);

        if (firstClientPublication) {
            var ownerAtWork = resolveProformaClient(saved);
            if (ownerAtWork == null) {
                log.warn("Proforma {} : aucun client rattaché, email non envoyé", saved.getNumero());
                return saved;
            }

            notificationService.sendInAppNotification(ownerAtWork, "Proforma disponible",
                    "Le proforma " + saved.getNumero() + " est disponible dans votre espace client pour consultation et validation.");
            String email = ownerAtWork.getEmail();
            if (email != null && !email.isBlank()) {
                String proformaNumero = saved.getNumero();
                byte[] pdfBytes = proformaGenerator.genererProformaPdf(saved, "AVEC_ENTETE");
                String emailTrimmed = email.trim();
                String html = preparerEmailAvecDecision(saved, ownerAtWork);
                log.info("Programmation de l'envoi email du proforma {} vers {}", proformaNumero, emailTrimmed);
                envoyerEmailAutomatiqueApresCommit(
                        emailTrimmed,
                        "Votre proposition de travaux · " + proformaNumero,
                        html,
                        "proforma_" + proformaNumero + ".pdf",
                        pdfBytes
                );
            } else {
                log.warn("Proforma {} : le client {} {} n'a pas d'adresse email, envoi ignoré",
                        saved.getNumero(), ownerAtWork.getFirstName(), ownerAtWork.getLastName());
            }
        }

        return saved;
    }

    private void envoyerEmailAutomatiqueApresCommit(String email, String sujet, String html,
            String nomFichier, byte[] pdfBytes) {
        Runnable envoi = () -> mailDeliveryAsyncService.sendEmailWithPdfAttachmentAsync(
                email, sujet, html, nomFichier, () -> pdfBytes, true);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    envoi.run();
                }
            });
        } else {
            envoi.run();
        }
    }

    @Override
    @Transactional
    public ProformaEmailSendResponse envoyerParEmailAvecDecision(Long id, String emailSaisi) {
        Proforma proforma = proformaRepository.findByIdForFactureConversion(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));
        if (proforma.getStatut() == StatutFacturation.ACCEPTE
                || proforma.getStatut() == StatutFacturation.CONVERTIE
                || proforma.getStatut() == StatutFacturation.PAYEE
                || proforma.getStatut() == StatutFacturation.PARTIELLEMENT_PAYEE) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Un proforma déjà accepté ou facturé ne peut plus être envoyé pour décision.");
        }

        Client client = resolveProformaClient(proforma);
        if (client == null || client.getEmail() == null || client.getEmail().isBlank()) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Aucune adresse e-mail n'est enregistrée pour le client de ce proforma.");
        }
        String emailClient = client.getEmail().trim();
        if (emailSaisi == null || !emailClient.equalsIgnoreCase(emailSaisi.trim())) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "L'adresse doit correspondre à celle enregistrée dans la fiche du client.");
        }

        if (proforma.getStatut() == StatutFacturation.REJETE) {
            proforma.setStatut(StatutFacturation.EN_ATTENTE);
        }
        proforma.setVisibleClient(true);
        String html = preparerEmailAvecDecision(proforma, client);
        Proforma saved = proforma;
        String numeroFichier = (saved.getNumero() == null ? id.toString() : saved.getNumero())
                .replaceAll("[^A-Za-z0-9._-]", "_");

        String sujet = "Votre proposition de travaux · " + saved.getNumero();
        String nomFichier = "proforma_" + numeroFichier + ".pdf";
        try {
            byte[] pdf = generatePdf(id);
            if (pdf == null || pdf.length == 0) {
                throw new IllegalStateException("Le PDF du proforma n'a pas pu être généré.");
            }
            emailService.sendHtmlEmailWithAttachmentSync(
                    emailClient, sujet, html, nomFichier, pdf, "application/pdf");
        } catch (Exception exception) {
            log.error("Échec de l'envoi du proforma {} par e-mail à {}", saved.getNumero(), emailClient, exception);
            throw new IllegalStateException(
                    "Le serveur de messagerie n'a pas accepté l'e-mail. Le proforma n'a pas été déclaré envoyé; réessayez.");
        }
        return new ProformaEmailSendResponse(emailClient, Boolean.TRUE.equals(saved.getVisibleClient()));
    }

    private String preparerEmailAvecDecision(Proforma proforma, Client client) {
        String emailClient = client.getEmail().trim();
        long previousIssuedAt = proforma.getEmailDecisionTokenIssuedAtMillis() == null
                ? 0L : proforma.getEmailDecisionTokenIssuedAtMillis();
        long issuedAtMillis = Math.max(System.currentTimeMillis(), previousIssuedAt + 1L);
        proforma.setEmailDecisionTokenIssuedAtMillis(issuedAtMillis);
        proformaRepository.save(proforma);

        String acceptToken = jwtUtil.generateProformaEmailActionToken(
                proforma.getId(), client.getId(), emailClient, "ACCEPTER", issuedAtMillis);
        String rejectToken = jwtUtil.generateProformaEmailActionToken(
                proforma.getId(), client.getId(), emailClient, "REFUSER", issuedAtMillis);
        String baseUrl = frontendUrl.replaceAll("/+$", "");
        String acceptUrl = baseUrl + "/proforma-decision?token=" + URLEncoder.encode(acceptToken, StandardCharsets.UTF_8);
        String rejectUrl = baseUrl + "/proforma-decision?token=" + URLEncoder.encode(rejectToken, StandardCharsets.UTF_8);
        return clientEmailTemplateService.proformaAvecDecision(
                client.getFirstName(), proforma.getNumero(), acceptUrl, rejectUrl, noticeTimbreFiscalEmail(proforma));
    }

    @Override
    @Transactional(readOnly = true)
    public ProformaEmailDecisionInfoResponse getEmailDecisionInfo(String token) {
        DecisionTokenClaims decision = parseDecisionToken(token);
        Proforma proforma = proformaRepository.findById(decision.proformaId())
                .orElseThrow(() -> new sn.oas.facturation.shared.exception.BadRequestException(
                        "Ce lien de décision n'est plus valide."));
        validateDecisionTokenForProforma(decision, proforma);
        return new ProformaEmailDecisionInfoResponse(
                proforma.getNumero(), decision.action(), proforma.getMontantTotal());
    }

    @Override
    @Transactional
    public ProformaEmailDecisionResponse repondreParEmail(String token) {
        DecisionTokenClaims decision = parseDecisionToken(token);
        Proforma proforma = proformaRepository.findByIdForFactureConversion(decision.proformaId())
                .orElseThrow(() -> new sn.oas.facturation.shared.exception.BadRequestException(
                        "Ce lien de décision n'est plus valide."));
        Client client = validateDecisionTokenForProforma(decision, proforma);

        if ("ACCEPTER".equals(decision.action())) {
            clientValider(client, proforma.getId());
            return new ProformaEmailDecisionResponse("ACCEPTE", "Votre accord a été enregistré.");
        }
        clientRefuser(client, proforma.getId());
        return new ProformaEmailDecisionResponse("REJETE", "Votre refus a été enregistré.");
    }

    private DecisionTokenClaims parseDecisionToken(String token) {
        try {
            Claims claims = jwtUtil.parseProformaEmailActionToken(token);
            Long proformaId = Long.valueOf(String.valueOf(claims.get("proforma_id")));
            Long clientId = Long.valueOf(String.valueOf(claims.get("client_id")));
            String issuedAt = String.valueOf(claims.get("issued_at_ms"));
            String action = claims.get("action", String.class);
            if (!("ACCEPTER".equals(action) || "REFUSER".equals(action))) {
                throw new IllegalArgumentException("Invalid action");
            }
            return new DecisionTokenClaims(proformaId, clientId, claims.getSubject(), action, Long.parseLong(issuedAt));
        } catch (Exception exception) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Ce lien de décision est invalide ou a expiré.");
        }
    }

    private Client validateDecisionTokenForProforma(DecisionTokenClaims decision, Proforma proforma) {
        Client client = resolveProformaClient(proforma);
        boolean issuedByLatestEmail = proforma.getEmailDecisionTokenIssuedAtMillis() != null
                && proforma.getEmailDecisionTokenIssuedAtMillis().equals(decision.issuedAtMillis());
        boolean recipientStillOwnsProforma = client != null && client.getId().equals(decision.clientId())
                && client.getEmail() != null && client.getEmail().trim().equalsIgnoreCase(decision.email());
        boolean pending = proforma.getStatut() == null || proforma.getStatut() == StatutFacturation.EN_ATTENTE;
        if (!issuedByLatestEmail || !recipientStillOwnsProforma || !Boolean.TRUE.equals(proforma.getVisibleClient())
                || !pending) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Ce lien de décision n'est plus valide. Contactez votre atelier pour obtenir un nouveau proforma.");
        }
        return client;
    }

    private record DecisionTokenClaims(Long proformaId, Long clientId, String email, String action, long issuedAtMillis) { }

    @Override
    @Transactional(readOnly = true)
    public byte[] generatePdf(Long id) {
        return generatePdf(id, "AVEC_ENTETE");
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] generatePdf(Long id, String layoutKey) {
        Proforma p = proformaRepository.findById(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));
        return proformaGenerator.genererProformaPdf(p, layoutKey);
    }

    @Override
    @Transactional
    public Facture convertToFacture(Long id) {
        log.info("Conversion du proforma id: {} en facture finale", id);
        Proforma proforma = proformaRepository.findById(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));

        if (proforma.getOrdreReparation() != null) {
            OrdreReparation ordreVerrouille = ordreReparationRepository.findByIdForFacturation(proforma.getOrdreReparation().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Ordre de réparation introuvable pour ce proforma."));
            proforma.setOrdreReparation(ordreVerrouille);
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Pour un ordre de réparation, convertissez le bon de livraison en facture. Le proforma seul ne peut pas créer la facture.");
        }
        proforma = proformaRepository.findByIdForFactureConversion(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));
        if (proforma.getStatut() != StatutFacturation.ACCEPTE) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Seul un proforma accepté par le client peut être converti en facture.");
        }
        if (factureRepository.findFirstByProformaId(id).isPresent()) {
            throw new sn.oas.facturation.shared.exception.ResourceAlreadyExistsException(
                    "Ce proforma a déjà été converti en facture.");
        }

        Client clientFacture = proforma.getClient();
        if (clientFacture == null) clientFacture = resolveProformaClient(proforma);
        LocalDateTime dateEcheance = clientFacture != null && clientFacture.getEcheance() != null && clientFacture.getEcheance() > 0
                ? LocalDateTime.now().plusDays(clientFacture.getEcheance()) : null;

        BigDecimal montantHT = proforma.getMontantHT() == null ? BigDecimal.ZERO : proforma.getMontantHT();
        boolean tvaApplicable = Boolean.TRUE.equals(proforma.getTvaApplicable())
                || (proforma.getTvaApplicable() == null && proforma.getMontantTVA() != null
                    && proforma.getMontantTVA().signum() > 0);
        BigDecimal montantTVA = tvaApplicable && proforma.getMontantTVA() != null
                ? proforma.getMontantTVA() : BigDecimal.ZERO;
        BigDecimal tauxTimbre = proforma.getTimbreFiscalRate() != null
                ? proforma.getTimbreFiscalRate() : fiscalConfigurationService.getCurrent().getTimbreFiscalRate();
        BigDecimal montantTimbre = tvaApplicable
                ? BigDecimal.ZERO : fiscalConfigurationService.calculateRate(montantHT, tauxTimbre);
        BigDecimal montantTTC = montantHT.add(montantTVA);
        BigDecimal ttcHistoriqueProforma = proforma.calculerMontantTtcAvecTimbre();
        BigDecimal montantAutre = (proforma.getMontantTotal() == null ? ttcHistoriqueProforma : proforma.getMontantTotal())
                .subtract(ttcHistoriqueProforma).max(BigDecimal.ZERO);
        BigDecimal montantTotalFacture = montantTTC.add(montantTimbre).add(montantAutre);

        Facture facture = Facture.builder()
                .numero("FA-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .dateCreation(LocalDateTime.now())
                .dateModification(LocalDateTime.now())
                .agent(authService.getAgentConnecte())
                .garage(proforma.getGarage())
                .proforma(proforma)
                .client(clientFacture)
                .vehicule(proforma.getVehicule() != null ? proforma.getVehicule() : proforma.getOrdreReparation() != null ? proforma.getOrdreReparation().getVehicule() : null)
                .ordreReparation(proforma.getOrdreReparation())
                .bonDeCommande(proforma.getBonDeCommande())
                .kilometrage(proforma.getKilometrage())
                .remarque(proforma.getRemarque())
                .numeroBonDeCommande(proforma.getBonDeCommande() != null ? proforma.getBonDeCommande().getNumero() : null)
                .montantHT(montantHT)
                .montantTVA(montantTVA)
                .tvaApplicable(tvaApplicable)
                .montantTTC(montantTTC)
                .montantTimbre(montantTimbre)
                .timbreFiscalRate(tauxTimbre)
                .tauxRemiseClient(proforma.getTauxRemiseClient())
                .montantRemiseClient(proforma.getMontantRemiseClient())
                .montantAutre(montantAutre)
                .montantTotal(montantTotalFacture)
                .montantPaye(BigDecimal.ZERO)
                .resteAPayer(montantTotalFacture)
                .statutPaiement(StatutPaiement.NON_PAYE)
                .dateEcheance(dateEcheance)
                .lignesFacturationPieces(new ArrayList<>())
                .lignesFacturationMainDoeuvres(new ArrayList<>())
                .build();

        for (LigneFacturationPiece lp : proforma.getLignesFacturationPieces()) {
            facture.getLignesFacturationPieces().add(LigneFacturationPiece.builder()
                    .facturation(facture)
                    .piece(lp.getPiece())
                    .isCustom(lp.getIsCustom())
                    .designationPds(lp.getDesignationPds())
                    .quantite(lp.getQuantite())
                    .prix(lp.getPrix())
                    .tauxRemise(lp.getTauxRemise())
                    .dateHeureSaisie(lp.getDateHeureSaisie())
                    .build());
        }

        for (LigneFacturationMainDoeuvre lm : proforma.getLignesFacturationMainDoeuvres()) {
            facture.getLignesFacturationMainDoeuvres().add(LigneFacturationMainDoeuvre.builder()
                    .facturation(facture)
                    .mainDoeuvre(lm.getMainDoeuvre())
                    .nbreHeure(lm.getNbreHeure())
                    .tarifHoraire(lm.getTarifHoraire())
                    .tauxRemise(lm.getTauxRemise())
                    .dateHeureSaisie(lm.getDateHeureSaisie())
                    .build());
        }

        Facture savedFacture = factureRepository.save(facture);
        proforma.setStatut(StatutFacturation.CONVERTIE);
        proformaRepository.save(proforma);
        String message = "Le proforma " + proforma.getNumero() + " a été converti en facture " + savedFacture.getNumero() + ".";
        if (clientFacture != null) {
            notificationService.sendInAppNotification(clientFacture, "Votre facture est disponible", message);
            String email = clientFacture.getEmail();
            if (email != null && !email.isBlank()) {
                Long factureId = savedFacture.getId();
                String factureNum = savedFacture.getNumero();
                String proformaNum = proforma.getNumero();
                mailDeliveryAsyncService.sendEmailWithPdfAttachmentAsync(
                        email,
                        "Votre facture " + factureNum,
                        clientEmailTemplateService.factureDepuisProforma(clientFacture.getFirstName(), proformaNum, factureNum),
                        "Facture_" + factureNum + ".pdf",
                        () -> factureService.generatePdf(factureId, "AVEC_ENTETE"),
                        true
                );
            }
        }
        if (savedFacture.getGarage() != null) {
            agentNotificationService.notifyRoleInGarage(Role.AGENT, savedFacture.getGarage(),
                    "Proforma converti en facture", message);
        }
        return savedFacture;
    }

    private Client resolveProformaClient(Proforma proforma) {
        if (proforma.getClient() != null) return proforma.getClient();
        OrdreReparation ordre = proforma.getOrdreReparation();
        if (ordre == null) return null;
        if (ordre.getClient() != null) return ordre.getClient();
        return ordre.getVehicule() == null ? null : ordre.getVehicule().getClient();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Proforma> getClientProformas(Client client) {
        return proformaRepository.findByClientIdOrderByDateCreationDesc(client.getId());
    }

    @Override
    @Transactional
    public Proforma clientValider(Client client, Long id) {
        log.info("Validation du proforma id: {} par le client: {}", id, client.getId());
        Proforma initial = proformaRepository.findById(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));
        assertClientOwnsVisibleProforma(client, initial);
        OrdreReparation ordreReparation = initial.getOrdreReparation() == null ? null
                : ordreReparationRepository.findByIdForFacturation(initial.getOrdreReparation().getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Ordre de réparation introuvable pour ce proforma."));
        Proforma proforma = proformaRepository.findByIdForFactureConversion(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));

        if (proforma.getStatut() == StatutFacturation.CONVERTIE) {
            throw new sn.oas.facturation.shared.exception.BadRequestException("Ce proforma est déjà converti en facture.");
        }

        assertClientOwnsVisibleProforma(client, proforma);

        boolean statusChanged = proforma.getStatut() != StatutFacturation.ACCEPTE;
        proforma.setStatut(StatutFacturation.ACCEPTE);

        if (ordreReparation != null) {
            verifierDiagnosticTermineAvantProgression(ordreReparation);
        }

        if (statusChanged) {
            agentNotificationService.notifyRoleInGarage(Role.CHEF_ATELIER, proforma.getGarage(),
                "Proforma Validé", "Le proforma " + proforma.getNumero() + " a été validé par le client.");
            envoyerConfirmationDecisionAuClient(client, proforma, true);
        }

        return proformaRepository.save(proforma);
    }

    @Override
    @Transactional
    public Proforma clientRefuser(Client client, Long id) {
        log.info("Refus du proforma id: {} par le client: {}", id, client.getId());
        Proforma proforma = proformaRepository.findByIdForFactureConversion(id)
                .map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new ResourceNotFoundException("Proforma non trouvé avec l'id : " + id));

        assertClientOwnsVisibleProforma(client, proforma);
        if (proforma.getStatut() == StatutFacturation.CONVERTIE
                || factureRepository.findFirstByProformaId(id).isPresent()) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Un proforma converti en facture ne peut plus être refusé.");
        }

        boolean statusChanged = proforma.getStatut() != StatutFacturation.REJETE;
        proforma.setStatut(StatutFacturation.REJETE);
        Proforma saved = proformaRepository.save(proforma);
        if (statusChanged) {
            String message = "Le proforma " + saved.getNumero() + " a été refusé par le client.";
            agentNotificationService.notifyRoleInGarage(Role.CHEF_ATELIER, saved.getGarage(), "Proforma refusé", message);
            agentNotificationService.notifyRoleInGarage(Role.AGENT, saved.getGarage(), "Proforma refusé par le client", message);
            envoyerConfirmationDecisionAuClient(client, saved, false);
        }
        return saved;
    }

    private void assertClientOwnsVisibleProforma(Client client, Proforma proforma) {
        var ordre = proforma.getOrdreReparation();
        var owner = proforma.getClient();
        if (owner == null) owner = ordre == null ? null : ordre.getClient();
        if (owner == null && ordre != null && ordre.getVehicule() != null) {
            owner = ordre.getVehicule().getClient();
        }
        if (owner == null || client == null || !owner.getId().equals(client.getId())) {
            throw new sn.oas.facturation.shared.exception.ForbiddenException("Accès non autorisé à ce proforma");
        }
        if (!Boolean.TRUE.equals(proforma.getVisibleClient())) {
            throw new sn.oas.facturation.shared.exception.BadRequestException("Ce proforma n'est pas encore disponible.");
        }
    }

    private void envoyerConfirmationDecisionAuClient(Client client, Proforma proforma, boolean accepted) {
        if (client == null || client.getEmail() == null || client.getEmail().isBlank()) return;
        String subject = accepted
                ? "Confirmation d'acceptation du proforma " + proforma.getNumero()
                : "Confirmation de refus du proforma " + proforma.getNumero();
        emailService.sendHtmlEmail(client.getEmail(), subject,
                clientEmailTemplateService.proformaDecisionConfirmee(
                        client.getFirstName(), proforma.getNumero(), accepted));
    }

    private int tauxRemiseApplicable(Client client) {
        if (client == null || client.getMontantRemise() == null) return 0;
        return Math.max(0, Math.min(100, client.getMontantRemise()));
    }

    private BigDecimal tauxRemisePieceDepuisOrdre(OrdreReparation ordre, LigneFacturationPieceRequest ligne,
                                                   java.util.Set<Long> dejaAssociees) {
        if (ligne.getTauxRemise() != null) return tauxRemise(ligne.getTauxRemise());
        if (ordre == null || ordre.getLignesOrdreReparationPieces() == null) return BigDecimal.ZERO;
        boolean personnalisée = Boolean.TRUE.equals(ligne.getIsCustom());
        return ordre.getLignesOrdreReparationPieces().stream()
                .filter(orLigne -> orLigne.getId() != null && !dejaAssociees.contains(orLigne.getId()))
                .filter(orLigne -> Boolean.TRUE.equals(orLigne.getIsCustom()) == personnalisée)
                .filter(orLigne -> personnalisée
                        ? java.util.Objects.equals(normaliserDesignation(orLigne.getDesignationPds()), normaliserDesignation(ligne.getDesignationPds()))
                        : orLigne.getPiece() != null && java.util.Objects.equals(orLigne.getPiece().getId(), ligne.getPieceId()))
                .findFirst()
                .map(orLigne -> { dejaAssociees.add(orLigne.getId()); return orLigne.getTauxRemise() == null ? BigDecimal.ZERO : orLigne.getTauxRemise(); })
                .orElse(BigDecimal.ZERO);
    }

    private BigDecimal tauxRemiseMoDepuisOrdre(OrdreReparation ordre, LigneFacturationMainDoeuvreRequest ligne,
                                                java.util.Set<Long> dejaAssociees) {
        if (ligne.getTauxRemise() != null) return tauxRemise(ligne.getTauxRemise());
        if (ordre == null || ordre.getLignesOrdreReparationMainDoeuvres() == null) return BigDecimal.ZERO;
        return ordre.getLignesOrdreReparationMainDoeuvres().stream()
                .filter(orLigne -> orLigne.getId() != null && !dejaAssociees.contains(orLigne.getId()))
                .filter(orLigne -> orLigne.getMainDoeuvre() != null
                        && java.util.Objects.equals(orLigne.getMainDoeuvre().getId(), ligne.getMainDoeuvreId()))
                .findFirst()
                .map(orLigne -> { dejaAssociees.add(orLigne.getId()); return orLigne.getTauxRemise() == null ? BigDecimal.ZERO : orLigne.getTauxRemise(); })
                .orElse(BigDecimal.ZERO);
    }

    private String normaliserDesignation(String designation) {
        return designation == null ? "" : designation.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private record PdsRequestKey(String designation, Integer prix, BigDecimal tauxRemise) {}

    private List<LigneFacturationPieceRequest> consoliderPdsIdentiques(List<LigneFacturationPieceRequest> lignes) {
        List<LigneFacturationPieceRequest> resultat = new ArrayList<>();
        Map<PdsRequestKey, Integer> indexParCle = new LinkedHashMap<>();
        for (LigneFacturationPieceRequest ligne : lignes) {
            if (!Boolean.TRUE.equals(ligne.getIsCustom()) || ligne.getDesignationPds() == null
                    || ligne.getDesignationPds().isBlank()) {
                resultat.add(ligne);
                continue;
            }
            if (ligne.getQuantite() == null || ligne.getQuantite() <= 0) {
                throw new IllegalArgumentException("La quantité de chaque pièce doit être supérieure à 0.");
            }
            PdsRequestKey cle = new PdsRequestKey(normaliserDesignation(ligne.getDesignationPds()),
                    ligne.getPrix() == null ? 0 : ligne.getPrix(), tauxRemise(ligne.getTauxRemise()).stripTrailingZeros());
            Integer index = indexParCle.get(cle);
            if (index == null) {
                indexParCle.put(cle, resultat.size());
                LigneFacturationPieceRequest copie = new LigneFacturationPieceRequest();
                copie.setId(ligne.getId());
                copie.setPieceId(ligne.getPieceId());
                copie.setQuantite(ligne.getQuantite());
                copie.setPrix(cle.prix());
                copie.setIsCustom(ligne.getIsCustom());
                copie.setDesignationPds(ligne.getDesignationPds().trim().replaceAll("\\s+", " "));
                copie.setTauxRemise(ligne.getTauxRemise());
                resultat.add(copie);
            } else {
                LigneFacturationPieceRequest existante = resultat.get(index);
                existante.setQuantite((existante.getQuantite() == null ? 0 : existante.getQuantite())
                        + (ligne.getQuantite() == null ? 0 : ligne.getQuantite()));
            }
        }
        return resultat;
    }

    private BigDecimal tauxRemise(Double taux) {
        if (taux == null) return BigDecimal.ZERO;
        if (!Double.isFinite(taux) || taux < 0 || taux > 100) {
            throw new IllegalArgumentException("Le taux de remise doit être compris entre 0 et 100 %.");
        }
        return BigDecimal.valueOf(taux);
    }

    private BigDecimal montantNet(BigDecimal montantBrut, BigDecimal taux) {
        BigDecimal tauxEffectif = taux == null ? BigDecimal.ZERO : taux;
        return montantBrut.multiply(BigDecimal.valueOf(100).subtract(tauxEffectif))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private String noticeTimbreFiscalEmail(Proforma proforma) {
        BigDecimal rate = proforma.getTimbreFiscalRate();
        if (rate == null) rate = fiscalConfigurationService.getCurrent().getTimbreFiscalRate();
        if (rate == null) rate = BigDecimal.ONE;
        boolean tvaApplicable = Boolean.TRUE.equals(proforma.getTvaApplicable())
                || (proforma.getTvaApplicable() == null && proforma.getMontantTVA() != null
                    && proforma.getMontantTVA().signum() > 0);
        boolean timbreHistorique = proforma.getMontantTimbre() != null
                && proforma.getMontantTimbre().signum() > 0;
        String etatDocument = timbreHistorique
                ? "Le montant de timbre historique déjà enregistré sur ce proforma est conservé dans son total. "
                : "Aucun timbre n'est ajouté au total de ce proforma. ";
        String regimeFacture = tvaApplicable
                ? "La facture émise avec TVA ne portera pas de timbre fiscal."
                : "Si une facture est émise en HT à partir de ce proforma, le timbre fiscal au taux de "
                    + rate.stripTrailingZeros().toPlainString()
                    + " % sera inclus une seule fois dans le total de la facture, dès son émission.";
        return "À noter : " + etatDocument + regimeFacture;
    }

    private void verifierDiagnosticTermineAvantProgression(OrdreReparation ordre) {
        StatutOrdreReparation statut = ordre.getStatut();
        if (statut != null && statut.getEtape() >= StatutOrdreReparation.PIECES_MO.getEtape()) return;
        var diagnostic = ordre.getDiagnostic();
        boolean technicienAffecte = diagnostic != null
                && ((diagnostic.getTechniciens() != null && !diagnostic.getTechniciens().isEmpty())
                || diagnostic.getTechnicien() != null);
        if (!technicienAffecte) {
            throw new IllegalArgumentException("Affectez au moins un technicien et terminez le diagnostic avant de créer ou valider le proforma.");
        }
        if (diagnostic.getStatut() != sn.oas.facturation.features.diagnostic.data.enums.StatutDiagnostic.TERMINE
                && diagnostic.getStatut() != sn.oas.facturation.features.diagnostic.data.enums.StatutDiagnostic.VALIDE) {
            throw new IllegalArgumentException("Le diagnostic doit être terminé avant de créer ou valider le proforma.");
        }
    }
}
