package sn.oas.facturation.features.ordreReparation.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import sn.oas.facturation.features.user.service.GarageAccess;
import sn.oas.facturation.features.bonDeCommande.data.entity.BonDeCommande;
import sn.oas.facturation.features.bonDeCommande.data.entity.LigneBonDeCommandePiece;
import sn.oas.facturation.features.bonDeCommande.data.enums.StatutBonCommande;
import sn.oas.facturation.features.bonDeCommande.repository.BonDeCommandeRepository;
import sn.oas.facturation.features.devisPrevisionnel.data.entity.DevisPrevisionnel;
import sn.oas.facturation.features.devisPrevisionnel.repository.DevisPrevisionnelRepository;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece;
import sn.oas.facturation.features.facturation.data.enums.StatutFacturation;
import sn.oas.facturation.features.ficheAtelier.data.entity.LigneReception;
import sn.oas.facturation.features.fournisseur.data.entity.Fournisseur;
import sn.oas.facturation.features.ordreReparation.data.entity.OrdreReparation;
import sn.oas.facturation.features.ordreReparation.data.enums.StatutOrdreReparation;
import sn.oas.facturation.features.piecedetache.repository.PieceDetacheRepository;
import sn.oas.facturation.features.piecedetache.service.CataloguePiecePricingPolicy;
import sn.oas.facturation.features.proforma.repository.ProformaRepository;
import sn.oas.facturation.features.ordreReparation.dto.OrdreReparationRequest;
import sn.oas.facturation.features.ordreReparation.repository.OrdreReparationRepository;
import sn.oas.facturation.features.rendezvous.repository.DemandeDerogationPlafondRepository;
import sn.oas.facturation.features.rendezvous.data.enums.StatutDemandeDerogationPlafond;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.features.vehicule.repository.VehiculeRepository;
import sn.oas.facturation.shared.documentNumber.DocumentType;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.technicien.repository.TechnicienRepository;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.features.ordreReparation.data.entity.LigneOrdreReparationPiece;
import sn.oas.facturation.features.ordreReparation.data.entity.LigneReceptionOrdre;
import sn.oas.facturation.features.ordreReparation.data.entity.LigneTravailOrdre;
import sn.oas.facturation.features.ordreReparation.data.entity.LigneOrdreReparationMainDoeuvre;
import sn.oas.facturation.features.ordreReparation.dto.LigneOrdreReparationPieceRequest;
import sn.oas.facturation.features.ordreReparation.dto.LigneOrdreReparationMainDoeuvreRequest;
import sn.oas.facturation.features.piecedetache.data.entity.PDP;
import sn.oas.facturation.features.piecedetache.data.entity.PieceDetache;
import sn.oas.facturation.features.main_doeuvre.data.entity.MainDoeuvre;
import sn.oas.facturation.features.main_doeuvre.repository.MainDoeuvreRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.transaction.annotation.Transactional;

import sn.oas.facturation.features.notification.service.AgentNotificationService;
import sn.oas.facturation.features.notification.service.NotificationService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Objects;
import sn.oas.facturation.features.proforma.service.ProformaService;
import sn.oas.facturation.features.proforma.data.entity.Proforma;
import sn.oas.facturation.features.proforma.dto.ProformaCreateRequest;
import sn.oas.facturation.features.proforma.dto.ProformaUpdateRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationPieceRequest;
import sn.oas.facturation.features.facturation.dto.LigneFacturationMainDoeuvreRequest;
import sn.oas.facturation.features.ordreReparation.dto.OrdreReparationLightDTO;
import sn.oas.facturation.features.ordreReparation.dto.OrdreReparationResponseDTO;
import sn.oas.facturation.features.ordreReparation.dto.VehiculeLightDTO;
import sn.oas.facturation.features.ordreReparation.dto.responses.ProformaSummaryDto;
import sn.oas.facturation.features.ordreReparation.dto.ClientLightDTO;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.repository.ClientRepository;
import sn.oas.facturation.features.client.service.PolitiqueFinanciereClientService;
import sn.oas.facturation.features.client.data.enums.TypeClient;
import sn.oas.facturation.features.diagnostic.data.entity.Diagnostic;
import sn.oas.facturation.features.diagnostic.data.entity.PieceJointeDiagnostic;
import sn.oas.facturation.features.diagnostic.data.entity.RemarqueDiagnostic;
import sn.oas.facturation.features.diagnostic.data.enums.StatutDiagnostic;
import sn.oas.facturation.features.diagnostic.data.enums.TypePieceJointe;
import sn.oas.facturation.features.diagnostic.dto.PieceJointeDiagnosticRequest;
import sn.oas.facturation.features.diagnostic.dto.PieceJointeDiagnosticResponse;
import sn.oas.facturation.features.diagnostic.dto.RemarqueDiagnosticResponse;
import sn.oas.facturation.features.diagnostic.repository.DiagnosticRepository;
import sn.oas.facturation.features.diagnostic.repository.PieceJointeDiagnosticRepository;
import sn.oas.facturation.features.diagnostic.repository.RemarqueDiagnosticRepository;
import sn.oas.facturation.features.ficheAtelier.data.entity.FicheAtelier;
import sn.oas.facturation.features.ficheAtelier.dto.FicheAtelierDetailsResponse;
import sn.oas.facturation.features.ficheAtelier.repository.FicheAtelierRepository;
import sn.oas.facturation.features.notification.service.EmailService;
import sn.oas.facturation.features.notification.service.ClientEmailTemplateService;
import sn.oas.facturation.features.ordreReparation.dto.responses.AdditionalStubs.LigneProformaMoDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.AdditionalStubs.LigneProformaPieceDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.ClientHeaderDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.LigneMoOrdreDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.LignePieceOrdreDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.FactureSummaryDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.OrdreReparationSummaryDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.PieceSummaryDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepApprovisionnementResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepAssignationResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepBonSortieResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepDiagnosticResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.DiagnosticSummaryDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.AdditionalStubs.TechnicienDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.AdditionalStubs.RemarqueDiagnosticDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.AdditionalStubs.PieceJointeDiagnosticDto;

import sn.oas.facturation.features.ordreReparation.dto.responses.StepLivraisonResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepBLResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepPaiementResponseDto;
import sn.oas.facturation.features.bonDeLivraison.data.entity.BonDeLivraison;
import sn.oas.facturation.features.facturation.data.entity.LigneFacturationMainDoeuvre;
import sn.oas.facturation.features.bonDeSortie.data.entity.BonDeSortie;
import sn.oas.facturation.features.bonDeSortie.data.entity.LigneBonDeSortiePiece;
import sn.oas.facturation.features.bonDeSortie.data.entity.LigneBonDeSortieMainDoeuvre;
import sn.oas.facturation.features.piecedetache.data.entity.PDG;
import sn.oas.facturation.features.proforma.dto.ProformaDetailsResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepPiecesMoResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepOrdreTravailResponseDto;
import sn.oas.facturation.features.ordreTravail.dto.OrdreTravailResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepFacturationResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepPretALivrerResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepProformaResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepReceptionResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.StepReparationResponseDto;
import sn.oas.facturation.features.ordreReparation.dto.responses.VehiculeHeaderDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.BaseStepDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepApprovisionnementDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepAssignationDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepBonSortieDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepDiagnosticDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepFacturationDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepLivraisonDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepPaiementDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepPiecesMoDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepPretALivrerDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepProformaDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepReceptionDto;
import sn.oas.facturation.features.ordreReparation.dto.steps.StepReparationDto;
import sn.oas.facturation.features.facture.dto.FactureResponse;
import sn.oas.facturation.features.facture.data.entity.Facture;
import sn.oas.facturation.features.noteDePrix.dto.NoteDePrixResponse;
import sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix;
import sn.oas.facturation.features.noteDePrix.repository.NoteDePrixRepository;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrdreReparationServiceImpl implements OrdreReparationService {

    private final OrdreReparationRepository ordreReparationRepository;
    private final ClientRepository clientRepository;
    private final VehiculeRepository vehiculeRepository;
    private final TechnicienRepository technicienRepository;
    private final ProformaRepository proformaRepository;
    private final PieceDetacheRepository pieceDetacheRepository;
    private final MainDoeuvreRepository mainDoeuvreRepository;
    private final AgentNotificationService agentNotificationService;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final ClientEmailTemplateService clientEmailTemplateService;
    private final sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService documentNumberGeneratorService;
    private final DiagnosticRepository diagnosticRepository;
    private final PieceJointeDiagnosticRepository pieceJointeDiagnosticRepository;
    private final RemarqueDiagnosticRepository remarqueDiagnosticRepository;
    private final FicheAtelierRepository ficheAtelierRepository;
    private final DevisPrevisionnelRepository devisPrevisionnelRepository;
    private final BonDeCommandeRepository bonDeCommandeRepository;
    private final sn.oas.facturation.features.ordreTravail.repository.OrdreTravailRepository ordreTravailRepository;
    private final sn.oas.facturation.features.facture.repository.FactureRepository factureRepository;
    private final sn.oas.facturation.features.bonDeLivraison.repository.BonDeLivraisonRepository bonDeLivraisonRepository;
    private final NoteDePrixRepository noteDePrixRepository;
    private final CataloguePiecePricingPolicy cataloguePiecePricingPolicy;
    private final PolitiqueFinanciereClientService politiqueFinanciereClientService;
    private final DemandeDerogationPlafondRepository demandeDerogationPlafondRepository;
    private final sn.oas.facturation.features.facture.service.FactureService factureService;
    private final sn.oas.facturation.features.noteDePrix.service.NoteDePrixPdfService noteDePrixPdfService;
    private final sn.oas.facturation.features.notification.service.MailDeliveryAsyncService mailDeliveryAsyncService;

    @Autowired
    @Lazy
    private ProformaService proformaService;

    @Override
    /*@Caching(evict = {
        @CacheEvict(value = "dashboard_super_agent", allEntries = true),
        @CacheEvict(value = "dashboard_chef_atelier", allEntries = true),
        @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    @Transactional
    public OrdreReparation createOrdreReparation(OrdreReparationRequest request) {
        if (request.getStatut() == StatutOrdreReparation.LIVRE) {
            throw new IllegalArgumentException("La livraison doit passer par la restitution du véhicule.");
        }
        if (request.getStatut() != null && request.getStatut() != StatutOrdreReparation.RECEPTION) {
            throw new IllegalArgumentException("Un nouvel ordre de réparation doit commencer à l'étape Réception.");
        }
        Vehicule vehicule = null;
        if (request.getVehiculeId() != null) {
            vehicule = vehiculeRepository.findById(request.getVehiculeId())
                    .orElseThrow(() -> new RuntimeException("Véhicule non trouvé"));
            if (!vehicule.isActif()) {
                throw new IllegalArgumentException("Ce véhicule est en attente d'activation par un agent.");
            }
        } else {
            throw new RuntimeException("L'ID du véhicule est obligatoire");
        }

        Client client = clientRepository.findByIdForUpdate(vehicule.getClient().getId())
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));
        var evaluation = politiqueFinanciereClientService.evaluerReservation(client);
        if (demandeDerogationPlafondRepository.findFirstByClientIdAndStatutOrderByDateDemandeDesc(
                client.getId(), StatutDemandeDerogationPlafond.EN_ATTENTE).isPresent()) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Une demande de dérogation est déjà en attente. Attendez la décision du Super Agent avant de démarrer une nouvelle réparation.");
        }
        if (!evaluation.workflowAutorise()) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    evaluation.motifBlocage() + " Une création directe d'OR ne peut pas démarrer un nouveau parcours. "
                    + "Commencez par un rendez-vous afin que la demande soit transmise au Super Agent.");
        }

        String numero = request.getNumero();
        if (numero == null || numero.trim().isEmpty()) {
            numero = documentNumberGeneratorService.generateNextNumber(sn.oas.facturation.shared.documentNumber.DocumentType.OR);
        }

        OrdreReparation ordreReparation = OrdreReparation.builder()
                .numero(numero)
                .descriptionTravaux(request.getDescriptionTravaux())
                .lignesTravaux(request.getLignesTravaux())
                .lignesReception(request.getLignesReception())
                .listeDefauts(request.getListeDefauts())
                .vehicule(vehicule)
                .client(vehicule.getClient())
                .statut(request.getStatut() != null ? request.getStatut() : StatutOrdreReparation.RECEPTION)
                .build();

        if (request.getLignesPieces() != null) {
            for (LigneOrdreReparationPieceRequest ligneReq : consoliderPdsIdentiques(request.getLignesPieces())) {
                PieceDetache piece = null;
                Integer prix = ligneReq.prix();
                
                if (Boolean.TRUE.equals(ligneReq.isCustom())) {
                    if (prix == null) prix = 0;
                } else {
                    piece = pieceDetacheRepository.findById(ligneReq.pieceId())
                            .orElseThrow(() -> new RuntimeException("Pièce non trouvée"));
                    piece = (PieceDetache) org.hibernate.Hibernate.unproxy(piece);
                    prix = (int) Math.round(cataloguePiecePricingPolicy.resolveForDocument(
                            piece, prix == null ? null : prix.doubleValue()));
                }

                ordreReparation.getLignesOrdreReparationPieces().add(LigneOrdreReparationPiece.builder()
                        .ordreReparation(ordreReparation)
                        .piece(piece)
                        .isCustom(Boolean.TRUE.equals(ligneReq.isCustom()))
                        .designationPds(ligneReq.designationPds())
                        .quantite(ligneReq.quantite())
                        .prix(prix)
                        .tauxRemise(tauxRemise(ligneReq.tauxRemise()))
                        .build());
            }
        }

        if (request.getLignesMainDoeuvres() != null) {
            for (LigneOrdreReparationMainDoeuvreRequest ligneReq : request.getLignesMainDoeuvres()) {
                MainDoeuvre md = mainDoeuvreRepository.findById(ligneReq.mainDoeuvreId())
                        .orElseThrow(() -> new RuntimeException("Main d'œuvre non trouvée"));
                ordreReparation.getLignesOrdreReparationMainDoeuvres().add(LigneOrdreReparationMainDoeuvre.builder()
                        .ordreReparation(ordreReparation)
                        .mainDoeuvre(md)
                        .nbreHeure(ligneReq.nbreHeure())
                        .prix(ligneReq.prix() != null ? ligneReq.prix()
                                : (md.getPrix() != null ? md.getPrix().intValue() : 0))
                        .tauxRemise(tauxRemise(ligneReq.tauxRemise()))
                        .build());
            }
        }

        OrdreReparation savedOrdre = ordreReparationRepository.save(ordreReparation);

        agentNotificationService.notifyRoleInGarage(Role.CHEF_ATELIER, savedOrdre.getGarage(),
                "Nouvel Ordre de Réparation",
                "Un nouvel ordre de réparation (" + savedOrdre.getNumero() + ") a été créé.");
        
        client = clientForOrder(savedOrdre);
        if (client != null && savedOrdre.getVehicule() != null) {
            notificationService.sendInAppNotification(client, "Ordre de réparation créé",
                    "L'ordre de réparation " + savedOrdre.getNumero() + " a été créé pour votre véhicule "
                            + savedOrdre.getVehicule().getImmatriculation() + ".");
            String clientEmail = client.getEmail();
            if (clientEmail != null && !clientEmail.isEmpty()) {
                emailService.sendHtmlEmail(
                        clientEmail,
                        "Votre prise en charge est ouverte · " + savedOrdre.getNumero(),
                        clientEmailTemplateService.ordreCree(client.getFirstName(), savedOrdre.getNumero(),
                                savedOrdre.getVehicule().getImmatriculation())
                );
            }
        }

        return savedOrdre;
    }

    @Override
    public Page<OrdreReparation> getAllOrdresReparation(int page, int size) {
        return getAllOrdresReparation(page, size, null);
    }

    @Override
    public Page<OrdreReparation> getAllOrdresReparation(int page, int size, String keyword) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100),
                Sort.by(Sort.Order.desc("updatedAt").nullsLast(), Sort.Order.desc("id")));
        if (keyword == null || keyword.isBlank()) return ordreReparationRepository.findAll(pageable);
        return ordreReparationRepository.searchOrdresReparation(keyword.trim(), pageable);
    }

    @Override
    public List<OrdreReparationLightDTO> getAllOrdresReparation() {
        return ordreReparationRepository.findAllWithVehiculeAndClient().stream()
                .map(this::mapToLightDTO)
                .collect(Collectors.toList());
    }

    private OrdreReparationLightDTO mapToLightDTO(OrdreReparation f) {
        ClientLightDTO clientDTO = null;
        var ownerAtWork = f.getClient() != null ? f.getClient() : (f.getVehicule() == null ? null : f.getVehicule().getClient());
        if (ownerAtWork != null) {
            clientDTO = ClientLightDTO.builder()
                    .id(ownerAtWork.getId())
                    .firstName(ownerAtWork.getFirstName())
                    .lastName(ownerAtWork.getLastName())
                    .phone(ownerAtWork.getPhone())
                    .build();
        }

        VehiculeLightDTO vehiculeDTO = null;
        if (f.getVehicule() != null) {
            vehiculeDTO = VehiculeLightDTO.builder()
                    .id(f.getVehicule().getId())
                    .immatriculation(f.getVehicule().getImmatriculation())
                    .marque(f.getVehicule().getMarque())
                    .modele(f.getVehicule().getModele())
                    .client(clientDTO)
                    .build();
        }

        return OrdreReparationLightDTO.builder()
                .id(f.getId())
                .numero(f.getNumero())
                .descriptionTravaux(f.getDescriptionTravaux())
                .dateCreation(f.getDateCreation())
                .dateSortie(f.getDateSortie())
                .statut(f.getStatut())
                .vehicule(vehiculeDTO)
                .hasPiecesOrMo(f.getHasPiecesOrMo())
                .build();
    }

    @Override
    public Optional<OrdreReparation> getOrdreReparationById(Long id) {
        return ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage);
    }

    @Override
    @Transactional(readOnly = true)
    public OrdreReparationResponseDTO getOrdreReparationResponseById(Long id) {
        OrdreReparation o = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        return mapToResponseDTO(o);
    }

    @Override
    @Transactional(readOnly = true)
    public OrdreReparationSummaryDto getOrdreReparationSummary(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Ordre de Réparation non trouvé"));
                
        OrdreReparationSummaryDto dto = new OrdreReparationSummaryDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        dto.setHasDiagnostic(ordre.getDiagnostic() != null);
        dto.setHasOrdreTravail(ordreTravailRepository.existsByOrdreReparationId(ordre.getId()));
        
        boolean hasPieces = ordre.getLignesOrdreReparationPieces() != null && !ordre.getLignesOrdreReparationPieces().isEmpty();
        boolean hasMo = ordre.getLignesOrdreReparationMainDoeuvres() != null && !ordre.getLignesOrdreReparationMainDoeuvres().isEmpty();
        dto.setHasPiecesMo(hasPieces || hasMo);

        if (ordre.getVehicule() != null) {
            VehiculeHeaderDto vehiculeDto = new VehiculeHeaderDto();
            vehiculeDto.setId(ordre.getVehicule().getId());
            vehiculeDto.setImmatriculation(ordre.getVehicule().getImmatriculation());
            vehiculeDto.setMarque(ordre.getVehicule().getMarque());
            vehiculeDto.setModele(ordre.getVehicule().getModele());
            
            if (ordre.getVehicule().getClient() != null) {
                ClientHeaderDto clientDto = new ClientHeaderDto();
                clientDto.setId(ordre.getVehicule().getClient().getId());
                clientDto.setFirstName(ordre.getVehicule().getClient().getFirstName());
                clientDto.setLastName(ordre.getVehicule().getClient().getLastName());
                vehiculeDto.setClient(clientDto);
            }
            dto.setVehicule(vehiculeDto);
        }

        return dto;
    }

    private OrdreReparationResponseDTO mapToResponseDTO(OrdreReparation o) {
        // Véhicule + Client
        OrdreReparationResponseDTO.VehiculeDto vehiculeDto = null;
        if (o.getVehicule() != null) {
            OrdreReparationResponseDTO.ClientDto clientDto = null;
            var ownerAtWork = o.getClient() != null ? o.getClient() : o.getVehicule().getClient();
            if (ownerAtWork != null) {
                clientDto = OrdreReparationResponseDTO.ClientDto.builder()
                        .id(ownerAtWork.getId())
                        .firstName(ownerAtWork.getFirstName())
                        .lastName(ownerAtWork.getLastName())
                        .phone(ownerAtWork.getPhone())
                        .build();
            }
            vehiculeDto = OrdreReparationResponseDTO.VehiculeDto.builder()
                    .id(o.getVehicule().getId())
                    .immatriculation(o.getVehicule().getImmatriculation())
                    .marque(o.getVehicule().getMarque())
                    .modele(o.getVehicule().getModele())
                    .kilometrage(o.getVehicule().getKilometrage() != null ? o.getVehicule().getKilometrage().intValue() : null)
                    .client(clientDto)
                    .build();
        }

        // Diagnostic
        OrdreReparationResponseDTO.DiagnosticDto diagnosticDto = null;
        if (o.getDiagnostic() != null) {
            diagnosticDto = OrdreReparationResponseDTO.DiagnosticDto.builder()
                    .id(o.getDiagnostic().getId())
                    .build();
        }

        // Techniciens (diagnostic)
        List<OrdreReparationResponseDTO.TechnicienDto> techniciens = null;
        if (o.getDiagnostic() != null) {
            List<Technicien> diagnosticiens = o.getDiagnostic().getTechniciens() != null && !o.getDiagnostic().getTechniciens().isEmpty()
                    ? new ArrayList<>(o.getDiagnostic().getTechniciens())
                    : (o.getDiagnostic().getTechnicien() != null ? List.of(o.getDiagnostic().getTechnicien()) : List.of());
            techniciens = diagnosticiens.stream().map(t -> OrdreReparationResponseDTO.TechnicienDto.builder()
                    .id(t.getId())
                    .firstName(t.getFirstName())
                    .lastName(t.getLastName())
                    .specialite(t.getSpecialite() != null ? t.getSpecialite().name() : null)
                    .build()).toList();
        }

        // Techniciens réparation
        List<OrdreReparationResponseDTO.TechnicienDto> techniciensReparation = null;
        if (o.getTechniciensReparation() != null) {
            techniciensReparation = o.getTechniciensReparation().stream()
                    .map(t -> OrdreReparationResponseDTO.TechnicienDto.builder()
                            .id(t.getId())
                            .firstName(t.getFirstName())
                            .lastName(t.getLastName())
                            .specialite(t.getSpecialite() != null ? t.getSpecialite().name() : null)
                            .build())
                    .collect(Collectors.toList());
        }

        // Bons de sortie
        List<OrdreReparationResponseDTO.BonDeSortieDto> bonsDeSortieDtos = null;
        if (o.getBonsDeSortie() != null && !o.getBonsDeSortie().isEmpty()) {
            bonsDeSortieDtos = o.getBonsDeSortie().stream()
                    .map(bs -> OrdreReparationResponseDTO.BonDeSortieDto.builder()
                            .id(bs.getId())
                            .reference(bs.getReference())
                            .statut(bs.getStatut() != null ? bs.getStatut().name() : null)
                            .build())
                    .collect(Collectors.toList());
        }

        // Lignes pièces
        List<OrdreReparationResponseDTO.LigneOrdreReparationPieceDto> lignesPieces = null;
        if (o.getLignesOrdreReparationPieces() != null) {
            lignesPieces = sn.oas.facturation.shared.OrdreAffichageLignes.plusRecentesEnPremier(
                    o.getLignesOrdreReparationPieces(), sn.oas.facturation.features.ordreReparation.data.entity.LigneOrdreReparationPiece::getId)
                    .stream().map(lp -> {
                OrdreReparationResponseDTO.PieceDto pieceDto = null;
                if (lp.getPiece() != null) {
                    pieceDto = OrdreReparationResponseDTO.PieceDto.builder()
                            .id(lp.getPiece().getId())
                            .reference(lp.getPiece().getReference())
                            .designation(lp.getPiece().getDesignation())
                            .prix(lp.getPiece().getPrixUnitaire() != null ? lp.getPiece().getPrixUnitaire() : null)
                            .type(lp.getPiece().getClass().getSimpleName())
                            .build();
                }
                return OrdreReparationResponseDTO.LigneOrdreReparationPieceDto.builder()
                        .id(lp.getId())
                        .piece(pieceDto)
                        .isCustom(lp.getIsCustom())
                        .designationPds(lp.getDesignationPds())
                        .quantite(lp.getQuantite())
                        .prix(lp.getPrix() != null ? lp.getPrix().doubleValue() : null)
                        .tauxRemise(lp.getTauxRemise() != null ? lp.getTauxRemise().doubleValue() : 0.0)
                        .dateHeureSaisie(lp.getDateHeureSaisie())
                        .build();
            }).collect(Collectors.toList());
        }

        // Lignes main d'oeuvre
        List<OrdreReparationResponseDTO.LigneOrdreReparationMainDoeuvreDto> lignesMo = null;
        if (o.getLignesOrdreReparationMainDoeuvres() != null) {
            lignesMo = o.getLignesOrdreReparationMainDoeuvres().stream().map(lm -> {
                OrdreReparationResponseDTO.MainDoeuvreDto moDto = null;
                if (lm.getMainDoeuvre() != null) {
                    OrdreReparationResponseDTO.CategorieDto catDto = null;
                    if (lm.getMainDoeuvre().getCategorie() != null) {
                        catDto = OrdreReparationResponseDTO.CategorieDto.builder()
                                .nom(lm.getMainDoeuvre().getCategorie().getNom())
                                .build();
                    }
                    moDto = OrdreReparationResponseDTO.MainDoeuvreDto.builder()
                            .id(lm.getMainDoeuvre().getId())
                            .prix(lm.getMainDoeuvre().getPrix() != null ? lm.getMainDoeuvre().getPrix().doubleValue() : null)
                            .nbreHeure(lm.getMainDoeuvre().getNbreHeure())
                            .description(lm.getMainDoeuvre().getDescription())
                            .categorie(catDto)
                            .build();
                }
                return OrdreReparationResponseDTO.LigneOrdreReparationMainDoeuvreDto.builder()
                        .id(lm.getId())
                        .mainDoeuvre(moDto)
                        .nbreHeure(lm.getNbreHeure())
                        .prix(lm.getPrix() != null ? lm.getPrix().doubleValue() : null)
                        .tauxRemise(lm.getTauxRemise() != null ? lm.getTauxRemise().doubleValue() : 0.0)
                        .dateHeureSaisie(lm.getDateHeureSaisie())
                        .build();
            }).collect(Collectors.toList());
        }

        return OrdreReparationResponseDTO.builder()
                .id(o.getId())
                .numero(o.getNumero())
                .descriptionTravaux(o.getDescriptionTravaux())
                .lignesTravaux(o.getLignesTravaux())
                .lignesReception(o.getLignesReception())
                .listeDefauts(o.getListeDefauts())
                .dateCreation(o.getDateCreation())
                .updatedAt(o.getUpdatedAt())
                .dateSortie(o.getDateSortie())
                .dateRestitution(o.getDateRestitution())
                .garantieMois(o.getGarantieMois())
                .ficheAtelierId(o.getFicheAtelier() == null ? null : o.getFicheAtelier().getId())
                .statut(o.getStatut())
                .vehicule(vehiculeDto)
                .diagnostic(diagnosticDto)
                .techniciens(techniciens)
                .techniciensReparation(techniciensReparation)
                .bonsDeSortie(bonsDeSortieDtos)
                .lignesOrdreReparationPieces(lignesPieces)
                .lignesOrdreReparationMainDoeuvres(lignesMo)
                .build();
    }

    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_chef_atelier", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public OrdreReparation updateOrdreReparation(Long id, OrdreReparationRequest request) {
        OrdreReparation ordreReparation = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        if (estOrdreTravailCree(ordreReparation)) {
            throw new IllegalArgumentException("L'OR ne peut plus être modifié après son passage à l'Ordre de Travail. Modifiez le proforma depuis son étape dédiée.");
        }
        if (ordreReparation.getVehicule() != null && !ordreReparation.getVehicule().isActif()) {
            throw new IllegalArgumentException("Ce véhicule est en attente d'activation par un agent.");
        }

        if (request.getNumero() != null)
            ordreReparation.setNumero(request.getNumero());
        verifierTravauxDemandesImmuables(ordreReparation, request.getDescriptionTravaux(), request.getLignesTravaux());
        if (request.getLignesReception() != null)
            throw new IllegalArgumentException("L'état des lieux de réception ne peut plus être modifié après la création de l'ordre.");
        if (request.getListeDefauts() != null)
            ordreReparation.setListeDefauts(request.getListeDefauts());
        if (request.getStatut() == StatutOrdreReparation.LIVRE)
            throw new IllegalArgumentException("La livraison doit passer par la restitution du véhicule.");
        if (ordreReparation.getStatut() == StatutOrdreReparation.LIVRE
                && request.getStatut() != null && request.getStatut() != StatutOrdreReparation.LIVRE)
            throw new IllegalArgumentException("Un ordre livré ne peut pas revenir à une étape précédente.");
        StatutOrdreReparation ancienStatut = ordreReparation.getStatut();
        if (request.getStatut() != null) {
            verifierTransitionStatut(ordreReparation, request.getStatut());
            verifierDiagnosticTermineAvantProgression(ordreReparation, request.getStatut());
            if (request.getStatut() == StatutOrdreReparation.ORDRE_DE_TRAVAIL
                    && (ordreReparation.getStatut() == null
                    || ordreReparation.getStatut().getEtape() < StatutOrdreReparation.ORDRE_DE_TRAVAIL.getEtape())) {
                verifierProformaAcceptePourPassageOT(ordreReparation);
            }
            ordreReparation.setStatut(request.getStatut());
        }
        if (request.getLignesPieces() != null || request.getLignesMainDoeuvres() != null) {
            if (request.getStatut() == null || request.getStatut().getEtape() < StatutOrdreReparation.PIECES_MO.getEtape()) {
                verifierEtapePiecesMoAccessible(ordreReparation);
            } else {
                verifierDiagnosticTermineAvantProgression(ordreReparation, request.getStatut());
            }
        }

        if (request.getVehiculeId() != null) {
            Vehicule vehicule = vehiculeRepository.findById(request.getVehiculeId())
                    .orElseThrow(() -> new RuntimeException("Véhicule non trouvé"));
            if (!vehicule.isActif()) {
                throw new IllegalArgumentException("Ce véhicule est en attente d'activation par un agent.");
            }
            ordreReparation.setVehicule(vehicule);
        }

        if (request.getLignesPieces() != null) {
            java.util.Map<Long, LigneOrdreReparationPiece> anciennesLignesParId = ordreReparation.getLignesOrdreReparationPieces().stream()
                    .filter(ligne -> ligne.getId() != null)
                    .collect(Collectors.toMap(LigneOrdreReparationPiece::getId, ligne -> ligne));
            ordreReparation.getLignesOrdreReparationPieces().clear();
            for (LigneOrdreReparationPieceRequest ligneReq : consoliderPdsIdentiques(request.getLignesPieces())) {
                PieceDetache piece = null;
                Integer prix = ligneReq.prix();
                
                if (Boolean.TRUE.equals(ligneReq.isCustom())) {
                    // Custom piece, pas de pièce en stock
                    if (prix == null) prix = 0;
                } else {
                    piece = pieceDetacheRepository.findById(ligneReq.pieceId())
                            .orElseThrow(() -> new RuntimeException("Pièce non trouvée"));
                    piece = (PieceDetache) org.hibernate.Hibernate.unproxy(piece);
                    prix = (int) Math.round(cataloguePiecePricingPolicy.resolveForDocument(
                            piece, prix == null ? null : prix.doubleValue()));
                }

                LigneOrdreReparationPiece ancienneLigne = ligneReq.id() != null ? anciennesLignesParId.get(ligneReq.id()) : null;
                ordreReparation.getLignesOrdreReparationPieces().add(LigneOrdreReparationPiece.builder()
                        .ordreReparation(ordreReparation)
                        .piece(piece)
                        .isCustom(Boolean.TRUE.equals(ligneReq.isCustom()))
                        .designationPds(ligneReq.designationPds())
                        .quantite(ligneReq.quantite())
                        .prix(prix)
                        .tauxRemise(tauxRemise(ligneReq.tauxRemise()))
                        .dateHeureSaisie(ancienneLigne != null ? ancienneLigne.getDateHeureSaisie() : null)
                        .dateHeureSaisieHistoriqueInconnue(ancienneLigne != null && ancienneLigne.getDateHeureSaisie() == null)
                        .build());
            }
        }

        if (request.getLignesMainDoeuvres() != null) {
            java.util.Map<Long, LigneOrdreReparationMainDoeuvre> anciennesLignesParId = ordreReparation.getLignesOrdreReparationMainDoeuvres().stream()
                    .filter(ligne -> ligne.getId() != null)
                    .collect(Collectors.toMap(LigneOrdreReparationMainDoeuvre::getId, ligne -> ligne));
            ordreReparation.getLignesOrdreReparationMainDoeuvres().clear();
            for (LigneOrdreReparationMainDoeuvreRequest ligneReq : request.getLignesMainDoeuvres()) {
                MainDoeuvre md = mainDoeuvreRepository.findById(ligneReq.mainDoeuvreId())
                        .orElseThrow(() -> new RuntimeException("Main d'œuvre non trouvée"));
                LigneOrdreReparationMainDoeuvre ancienneLigne = ligneReq.id() != null ? anciennesLignesParId.get(ligneReq.id()) : null;
                ordreReparation.getLignesOrdreReparationMainDoeuvres().add(LigneOrdreReparationMainDoeuvre.builder()
                        .ordreReparation(ordreReparation)
                        .mainDoeuvre(md)
                        .nbreHeure(ligneReq.nbreHeure())
                        .prix(ligneReq.prix() != null ? ligneReq.prix()
                                : (md.getPrix() != null ? md.getPrix().intValue() : 0))
                        .tauxRemise(tauxRemise(ligneReq.tauxRemise()))
                        .dateHeureSaisie(ancienneLigne != null ? ancienneLigne.getDateHeureSaisie() : null)
                        .dateHeureSaisieHistoriqueInconnue(ancienneLigne != null && ancienneLigne.getDateHeureSaisie() == null)
                        .build());
            }
        }

        ordreReparation.setUpdatedAt(LocalDateTime.now());
        ordreReparation = ordreReparationRepository.save(ordreReparation);

        // Auto-create proforma if pieces or MO are added and it doesn't exist yet
        if ((request.getLignesPieces() != null && !request.getLignesPieces().isEmpty()) ||
                (request.getLignesMainDoeuvres() != null && !request.getLignesMainDoeuvres().isEmpty())) {

            if (proformaRepository.findByOrdreReparationId(ordreReparation.getId()).isEmpty()) {
                ProformaCreateRequest pcr = new ProformaCreateRequest();
                pcr.setOrdreReparationId(ordreReparation.getId());
                pcr.setClientId(
                        ordreReparation.getVehicule().getClient() != null ? ordreReparation.getVehicule().getClient().getId()
                                : null);
                pcr.setVehiculeId(ordreReparation.getVehicule().getId());
                pcr.setKilometrage(ordreReparation.getVehicule().getKilometrage() != null
                        ? ordreReparation.getVehicule().getKilometrage()
                        : 0.0);

                if (ordreReparation.getLignesOrdreReparationPieces() != null) {
                    pcr.setLignesPieces(ordreReparation.getLignesOrdreReparationPieces().stream().map(lp -> {
                        LigneFacturationPieceRequest lr = new LigneFacturationPieceRequest();
                        lr.setPieceId(lp.getPiece() != null ? lp.getPiece().getId() : null);
                        lr.setQuantite(lp.getQuantite());
                        lr.setPrix(lp.getPrix());
                        lr.setTauxRemise(lp.getTauxRemise() != null ? lp.getTauxRemise().doubleValue() : 0.0);
                        lr.setIsCustom(lp.getIsCustom());
                        lr.setDesignationPds(lp.getDesignationPds());
                        return lr;
                    }).collect(Collectors.toList()));
                }

                if (ordreReparation.getLignesOrdreReparationMainDoeuvres() != null) {
                    pcr.setLignesMainDoeuvres(ordreReparation.getLignesOrdreReparationMainDoeuvres().stream().map(lm -> {
                        LigneFacturationMainDoeuvreRequest lmr = new LigneFacturationMainDoeuvreRequest();
                        lmr.setMainDoeuvreId(lm.getMainDoeuvre() != null ? lm.getMainDoeuvre().getId() : null);
                        lmr.setNbreHeure(lm.getNbreHeure());
                        lmr.setTarifHoraire(lm.getPrix());
                        lmr.setTauxRemise(lm.getTauxRemise() != null ? lm.getTauxRemise().doubleValue() : 0.0);
                        return lmr;
                    }).collect(Collectors.toList()));
                }

                proformaService.create(pcr);
                // proformaService.create already sets OrdreReparation status to
                // EN_ATTENTE_PROFORMA
            }
        }

        if (ordreReparation.getStatut() == StatutOrdreReparation.PROFORMA
                && ancienStatut != StatutOrdreReparation.PROFORMA) {
            envoyerProformaAutomatique(ordreReparation);
        }

        return ordreReparation;
    }

    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_chef_atelier", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public void deleteOrdreReparation(Long id) {
        OrdreReparation ordreReparation = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        ordreReparationRepository.delete(ordreReparation);
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_chef_atelier", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public void assignTechnicien(Long ficheId, Long technicienId) {
        OrdreReparation fiche = ordreReparationRepository.findById(ficheId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        Technicien technicien = technicienRepository.findById(technicienId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Technicien non trouvé"));

        verifierTechnicienDuGarage(technicien, fiche);
        if (estOrdreTravailCree(fiche)) {
            throw new IllegalArgumentException("Les techniciens du diagnostic ne peuvent plus être modifiés après la création de l'Ordre de Travail.");
        }

        Diagnostic diag = fiche.getDiagnostic();
        if (diag == null) {
            diag = Diagnostic.builder()
                    .ordreReparation(fiche)
                    .garage(fiche.getGarage())
                    .technicien(technicien)
                    .statut(StatutDiagnostic.EN_ATTENTE)
                    .build();
            fiche.setDiagnostic(diag);
        }
        diag.ajouterTechnicien(technicien);
        if (diag.getStatut() == null || diag.getStatut() == StatutDiagnostic.EN_ATTENTE) {
            diag.setStatut(StatutDiagnostic.EN_COURS);
            if (diag.getDateDebut() == null) diag.setDateDebut(LocalDateTime.now());
        }
        if (fiche.getStatut() == null || fiche.getStatut() == StatutOrdreReparation.RECEPTION) {
            fiche.setStatut(StatutOrdreReparation.DIAGNOSTIC);
        }
        fiche.setUpdatedAt(LocalDateTime.now());
        ordreReparationRepository.save(fiche);
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_chef_atelier", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public void removeTechnicien(Long ficheId, Long technicienId) {
        OrdreReparation fiche = ordreReparationRepository.findById(ficheId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        if (estOrdreTravailCree(fiche)) {
            throw new IllegalArgumentException("Les techniciens du diagnostic ne peuvent plus être modifiés après la création de l'Ordre de Travail.");
        }
        if (fiche.getDiagnostic() != null) {
            fiche.getDiagnostic().retirerTechnicien(technicienId);
            if (fiche.getDiagnostic().getTechniciens().isEmpty()
                    && fiche.getDiagnostic().getStatut() == StatutDiagnostic.EN_COURS) {
                fiche.getDiagnostic().setStatut(StatutDiagnostic.EN_ATTENTE);
                fiche.getDiagnostic().setDateDebut(null);
            }
            fiche.setUpdatedAt(LocalDateTime.now());
            ordreReparationRepository.save(fiche);
        }
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_chef_atelier", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public void assignTechnicienReparation(Long ficheId, Long technicienId) {
        OrdreReparation fiche = ordreReparationRepository.findById(ficheId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        Technicien technicien = technicienRepository.findById(technicienId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Technicien non trouvé"));

        if (!fiche.getTechniciensReparation().contains(technicien)) {
            fiche.getTechniciensReparation().add(technicien);
            fiche.setUpdatedAt(LocalDateTime.now());
            ordreReparationRepository.save(fiche);
        }
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_chef_atelier", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public void removeTechnicienReparation(Long ficheId, Long technicienId) {
        OrdreReparation fiche = ordreReparationRepository.findById(ficheId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        Technicien technicien = technicienRepository.findById(technicienId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Technicien non trouvé"));

        fiche.getTechniciensReparation().remove(technicien);
        fiche.setUpdatedAt(LocalDateTime.now());
        ordreReparationRepository.save(fiche);
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_chef_atelier", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public OrdreReparation updateStatut(Long id, String statut) {
        OrdreReparation fiche = ordreReparationRepository.findByIdForFacturation(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StatutOrdreReparation newStatut;
        try {
            newStatut = StatutOrdreReparation.valueOf(statut);
        } catch (IllegalArgumentException e) {
            throw new RuntimeException("Statut invalide : " + statut);
        }

        if (newStatut == StatutOrdreReparation.LIVRE) {
            throw new IllegalArgumentException("La restitution avec signature et garantie doit être validée avant la livraison.");
        }
        if (fiche.getStatut() == StatutOrdreReparation.LIVRE) {
            throw new IllegalArgumentException("Un ordre livré ne peut pas revenir à une étape précédente.");
        }
        StatutOrdreReparation ancienStatut = fiche.getStatut();
        verifierTransitionStatut(fiche, newStatut);
        verifierDiagnosticTermineAvantProgression(fiche, newStatut);
        if (newStatut == StatutOrdreReparation.ORDRE_DE_TRAVAIL
                && (ancienStatut == null || ancienStatut.getEtape() < StatutOrdreReparation.ORDRE_DE_TRAVAIL.getEtape())) {
            verifierProformaAcceptePourPassageOT(fiche);
        }

        fiche.setStatut(newStatut);
        fiche.setUpdatedAt(LocalDateTime.now());
        OrdreReparation savedFiche = ordreReparationRepository.save(fiche);

        if (newStatut != ancienStatut && newStatut == StatutOrdreReparation.PROFORMA) {
            envoyerProformaAutomatique(savedFiche);
        } else if (newStatut != ancienStatut && newStatut == StatutOrdreReparation.ORDRE_DE_TRAVAIL) {
            agentNotificationService.notifyRoleInGarage(Role.AGENT_MAGASIN, savedFiche.getGarage(),
                    "Ordre de travail pour " + savedFiche.getNumero(),
                    "La fiche " + savedFiche.getNumero() + " est passée en Ordre de Travail.");
        } else if (newStatut != ancienStatut && (newStatut == StatutOrdreReparation.FACTURATION || newStatut == StatutOrdreReparation.PRET_A_LIVRER)) {
            Client client = clientForOrder(savedFiche);
            if (client != null && savedFiche.getVehicule() != null) {
                notificationService.sendInAppNotification(client, "Véhicule prêt à récupérer",
                        "Les réparations de votre véhicule " + savedFiche.getVehicule().getImmatriculation()
                                + " sont terminées. Vous pouvez venir le récupérer.");
                String clientEmail = client.getEmail();
                if (clientEmail != null && !clientEmail.isEmpty()) {
                    emailService.sendHtmlEmail(
                            clientEmail,
                            "Votre véhicule est prêt · " + savedFiche.getVehicule().getImmatriculation(),
                            clientEmailTemplateService.vehiculePret(client.getFirstName(), savedFiche.getNumero(),
                                    savedFiche.getVehicule().getImmatriculation())
                    );
                }
            }
        }

        return savedFiche;
    }

    private void envoyerProformaAutomatique(OrdreReparation ordre) {
        if (ordre == null || ordre.getId() == null || proformaService == null) {
            return;
        }
        proformaRepository.findByOrdreReparationId(ordre.getId()).ifPresent(proforma -> {
            if (!Boolean.TRUE.equals(proforma.getVisibleClient())) {
                proformaService.validerEnvoi(proforma.getId());
            }
        });
    }

    @Override
    @Transactional
    public OrdreReparation restituerVehicule(Long id, String signature, Integer garantieMois) {
        OrdreReparation ordre = ordreReparationRepository.findByIdForRestitution(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new sn.oas.facturation.shared.exception.ResourceNotFoundException("Ordre de réparation introuvable"));
        if (ordre.getStatut() != StatutOrdreReparation.FACTURATION && ordre.getStatut() != StatutOrdreReparation.PRET_A_LIVRER) {
            throw new IllegalArgumentException("Le véhicule doit être prêt à livrer / facturé avant sa restitution.");
        }
        if (!bonDeLivraisonRepository.existsByOrdreReparationId(ordre.getId())) {
            throw new IllegalArgumentException("Créez le bon de livraison à partir des bons de sortie avant de restituer le véhicule.");
        }
        boolean hasFacture = factureRepository.findFirstByOrdreReparationId(ordre.getId()).isPresent();
        var noteDuBon = hasFacture ? java.util.Optional.<sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix>empty()
                : bonDeLivraisonRepository.findByOrdreReparationId(ordre.getId())
                .flatMap(bl -> noteDePrixRepository.findByBonDeLivraisonId(bl.getId()))
                .filter(note -> note.getOrdreReparation() != null
                        && ordre.getId().equals(note.getOrdreReparation().getId()));
        if (!hasFacture && noteDuBon.isEmpty()) {
            throw new IllegalArgumentException("Créez une facture ou une note de prix à partir du bon de livraison avant la restitution.");
        }
        FicheAtelier fiche = ordre.getFicheAtelier();
        if (ordre.getDateRestitution() != null) {
            throw new IllegalArgumentException("La restitution a déjà été enregistrée.");
        }
        if (signature == null || signature.length() > 1_500_000
                || !signature.matches("^data:image/png;base64,[A-Za-z0-9+/=]+$")) {
            throw new IllegalArgumentException("Une signature PNG valide est obligatoire.");
        }
        int duree = garantieMois == null ? 1 : garantieMois;
        if (duree < 1 || duree > 120) {
            throw new IllegalArgumentException("La garantie doit durer entre 1 et 120 mois.");
        }
        LocalDateTime maintenant = LocalDateTime.now();
        if (fiche != null) {
            fiche.setSignatureSortieBase64(signature);
            fiche.setGarantieMois(duree);
            fiche.setGarantie(duree + " mois après restitution");
            ficheAtelierRepository.save(fiche);
        }
        ordre.setSignatureRestitutionBase64(signature);
        ordre.setDateRestitution(maintenant);
        ordre.setGarantieMois(duree);
        ordre.setDateSortie(maintenant);
        ordre.setStatut(StatutOrdreReparation.LIVRE);
        ordre.setUpdatedAt(maintenant);
        OrdreReparation saved = ordreReparationRepository.save(ordre);
        Client client = clientForOrder(saved);
        if (client != null && saved.getVehicule() != null) {
            notificationService.sendNotification(client, "Véhicule restitué",
                    "La restitution de votre véhicule " + saved.getVehicule().getImmatriculation()
                            + " a été enregistrée. Votre garantie est de " + duree + " mois.");
        }
        envoyerEmailRestitution(saved, client, duree, noteDuBon.orElse(null));
        return saved;
    }

    /**
     * Envoie au client, après validation de la transaction, l'email de restitution avec
     * la facture si elle est validée, sinon la note de prix de l'ordre.
     */
    private void envoyerEmailRestitution(OrdreReparation ordre, Client client, int garantieMois,
            sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix noteDuBon) {
        if (client == null || client.getEmail() == null || client.getEmail().isBlank()) return;
        String email = client.getEmail();
        String immat = ordre.getVehicule() == null ? "" : ordre.getVehicule().getImmatriculation();
        var facture = factureRepository.findFirstByOrdreReparationId(ordre.getId())
                .filter(f -> f.getDateValidation() != null);
        var note = facture.isPresent() ? java.util.Optional.<sn.oas.facturation.features.noteDePrix.data.entity.NoteDePrix>empty()
                : noteDuBon != null ? java.util.Optional.of(noteDuBon)
                : noteDePrixRepository.findFirstByOrdreReparationId(ordre.getId());
        String sujet = "Restitution de votre véhicule · " + ordre.getNumero();
        Runnable envoi;
        if (facture.isPresent()) {
            Long id = facture.get().getId();
            String numero = facture.get().getNumero();
            String corps = clientEmailTemplateService.vehiculeRestitue(client.getFirstName(), ordre.getNumero(), immat, garantieMois, "facture");
            envoi = () -> mailDeliveryAsyncService.sendEmailWithPdfAttachmentAsync(email, sujet, corps,
                    "facture_" + numero + ".pdf", () -> factureService.generatePdf(id, "AVEC_ENTETE"), true);
        } else if (note.isPresent()) {
            Long id = note.get().getId();
            String numero = note.get().getNumero();
            String corps = clientEmailTemplateService.vehiculeRestitue(client.getFirstName(), ordre.getNumero(), immat, garantieMois, "note de prix");
            envoi = () -> mailDeliveryAsyncService.sendEmailWithPdfAttachmentAsync(email, sujet, corps,
                    "note_de_prix_" + numero + ".pdf", () -> noteDePrixPdfService.generatePdf(id, "AVEC_ENTETE"), true);
        } else {
            String corps = clientEmailTemplateService.vehiculeRestitue(client.getFirstName(), ordre.getNumero(), immat, garantieMois, null);
            envoi = () -> mailDeliveryAsyncService.executeAsync(() -> emailService.sendHtmlEmail(email, sujet, corps));
        }
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() { envoi.run(); }
                    });
        } else {
            envoi.run();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByVehiculeIdAndStatutNotIn(Long vehiculeId, List<StatutOrdreReparation> statuts) {
        return ordreReparationRepository.existsByVehiculeIdAndStatutNotIn(vehiculeId, statuts);
    }

    // ─── Pièces jointes de diagnostic ──────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<PieceJointeDiagnosticResponse> getPiecesJointesDiagnostic(Long ordreReparationId, TypePieceJointe type) {
        ordreReparationRepository.findById(ordreReparationId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Ordre de réparation non trouvé"));
        List<PieceJointeDiagnostic> pieces = type != null
                ? pieceJointeDiagnosticRepository.findByDiagnosticOrdreReparationIdAndTypeOrderByCreatedAtDesc(ordreReparationId, type)
                : pieceJointeDiagnosticRepository.findByDiagnosticOrdreReparationIdOrderByCreatedAtDesc(ordreReparationId);
        return pieces.stream().map(this::toPieceJointeResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public PieceJointeDiagnosticResponse addPieceJointeDiagnostic(Long ordreReparationId, PieceJointeDiagnosticRequest request) {
        OrdreReparation ordreReparation = ordreReparationRepository.findById(ordreReparationId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Ordre de réparation non trouvé"));
        if (request.getUrl() == null || request.getUrl().trim().isEmpty()) {
            throw new RuntimeException("L'URL de la pièce jointe est obligatoire");
        }
        if (request.getType() == null) {
            throw new RuntimeException("Le type de la pièce jointe est obligatoire");
        }

        Diagnostic diag = diagnosticRepository.findByOrdreReparationId(ordreReparationId).orElse(null);
        if (diag == null) {
            diag = ordreReparation.getDiagnostic();
        }
        if (diag == null) {
            diag = Diagnostic.builder()
                    .ordreReparation(ordreReparation)
                    .garage(ordreReparation.getGarage())
                    .statut(StatutDiagnostic.EN_COURS)
                    .build();
            diag = diagnosticRepository.save(diag);
            ordreReparation.setDiagnostic(diag);
            ordreReparationRepository.save(ordreReparation);
        }

        OrdreReparation orRef = diag.getOrdreReparation() != null ? diag.getOrdreReparation() : ordreReparation;
        PieceJointeDiagnostic pieceJointe = PieceJointeDiagnostic.builder()
                .diagnostic(diag)
                .ordreReparation(orRef)
                .url(request.getUrl())
                .type(request.getType())
                .remarque(request.getRemarque())
                .build();

        return toPieceJointeResponse(pieceJointeDiagnosticRepository.save(pieceJointe));
    }

    @Override
    @Transactional
    public void deletePieceJointeDiagnostic(Long ordreReparationId, Long pieceJointeId) {
        ordreReparationRepository.findById(ordreReparationId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Ordre de réparation non trouvé"));
        PieceJointeDiagnostic pieceJointe = pieceJointeDiagnosticRepository.findById(pieceJointeId)
                .orElseThrow(() -> new RuntimeException("Pièce jointe non trouvée"));
        if (pieceJointe.getDiagnostic() == null || pieceJointe.getDiagnostic().getOrdreReparation() == null
                || !pieceJointe.getDiagnostic().getOrdreReparation().getId().equals(ordreReparationId)) {
            throw new RuntimeException("Cette pièce jointe n'appartient pas à cet ordre de réparation");
        }
        pieceJointeDiagnosticRepository.delete(pieceJointe);
    }

    private PieceJointeDiagnosticResponse toPieceJointeResponse(PieceJointeDiagnostic p) {
        String techNom = null;
        if (p.getTechnicien() != null) {
            String prenom = p.getTechnicien().getFirstName() != null ? p.getTechnicien().getFirstName() : "";
            String nom = p.getTechnicien().getLastName() != null ? p.getTechnicien().getLastName() : "";
            techNom = (prenom + " " + nom).trim();
            if (techNom.isEmpty()) techNom = p.getTechnicien().getUsername();
        }
        Long orId = (p.getDiagnostic() != null && p.getDiagnostic().getOrdreReparation() != null)
                ? p.getDiagnostic().getOrdreReparation().getId()
                : (p.getOrdreReparation() != null ? p.getOrdreReparation().getId() : null);
        return PieceJointeDiagnosticResponse.builder()
                .id(p.getId())
                .ordreReparationId(orId)
                .url(p.getUrl())
                .type(p.getType())
                .remarque(p.getRemarque())
                .technicienNom(techNom)
                .createdAt(p.getCreatedAt())
                .build();
    }

    // ─── Remarques de diagnostic ────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<RemarqueDiagnosticResponse> getRemarquesDiagnostic(Long ordreReparationId) {
        ordreReparationRepository.findById(ordreReparationId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Ordre de réparation non trouvé"));
        return remarqueDiagnosticRepository.findByOrdreReparationIdOrderByCreatedAtDesc(ordreReparationId)
                .stream().map(this::toRemarqueResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public RemarqueDiagnosticResponse addRemarqueDiagnostic(Long ordreReparationId, Technicien technicien, String contenu) {
        OrdreReparation ordreReparation = ordreReparationRepository.findById(ordreReparationId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Ordre de réparation non trouvé"));
        if (contenu == null || contenu.trim().isEmpty()) {
            throw new RuntimeException("Le contenu de la remarque ne peut pas être vide");
        }

        Diagnostic diag = diagnosticRepository.findByOrdreReparationId(ordreReparationId).orElse(null);
        if (diag == null) {
            diag = ordreReparation.getDiagnostic();
        }
        if (diag == null) {
            diag = Diagnostic.builder()
                    .ordreReparation(ordreReparation)
                    .garage(ordreReparation.getGarage())
                    .technicien(technicien)
                    .statut(StatutDiagnostic.EN_COURS)
                    .build();
            diag = diagnosticRepository.save(diag);
            ordreReparation.setDiagnostic(diag);
            ordreReparationRepository.save(ordreReparation);
        }

        OrdreReparation orRef = diag.getOrdreReparation() != null ? diag.getOrdreReparation() : ordreReparation;
        RemarqueDiagnostic remarque = RemarqueDiagnostic.builder()
                .diagnostic(diag)
                .ordreReparation(orRef)
                .technicien(technicien)
                .contenu(contenu.trim())
                .build();
        return toRemarqueResponse(remarqueDiagnosticRepository.save(remarque));
    }

    @Override
    @Transactional
    public void deleteRemarqueDiagnostic(Long ordreReparationId, Long remarqueId) {
        ordreReparationRepository.findById(ordreReparationId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Ordre de réparation non trouvé"));
        RemarqueDiagnostic r = remarqueDiagnosticRepository.findById(remarqueId)
                .orElseThrow(() -> new RuntimeException("Remarque non trouvée"));
        boolean matchOr = (r.getOrdreReparation() != null && r.getOrdreReparation().getId().equals(ordreReparationId))
                || (r.getDiagnostic() != null && r.getDiagnostic().getOrdreReparation() != null
                && r.getDiagnostic().getOrdreReparation().getId().equals(ordreReparationId));
        if (!matchOr) {
            throw new RuntimeException("Cette remarque n'appartient pas à cet ordre de réparation");
        }
        remarqueDiagnosticRepository.delete(r);
    }

    private RemarqueDiagnosticResponse toRemarqueResponse(RemarqueDiagnostic r) {
        String techNom = null;
        if (r.getTechnicien() != null) {
            String prenom = r.getTechnicien().getFirstName() != null ? r.getTechnicien().getFirstName() : "";
            String nom = r.getTechnicien().getLastName() != null ? r.getTechnicien().getLastName() : "";
            techNom = (prenom + " " + nom).trim();
            if (techNom.isEmpty()) techNom = r.getTechnicien().getUsername();
        }
        Long orId = (r.getDiagnostic() != null && r.getDiagnostic().getOrdreReparation() != null)
                ? r.getDiagnostic().getOrdreReparation().getId()
                : null;
        return RemarqueDiagnosticResponse.builder()
                .id(r.getId())
                .ordreReparationId(orId)
                .technicienNom(techNom)
                .contenu(r.getContenu())
                .createdAt(r.getCreatedAt())
                .build();
    }

    // ─── Lien Fiche Atelier → Ordre de réparation ──────────────────────

    @Override
    @Transactional
    public OrdreReparation createFromFicheAtelier(Long ficheAtelierId) {
        FicheAtelier ficheAtelier = ficheAtelierRepository.findById(ficheAtelierId).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));

        Optional<OrdreReparation> existingExact = ordreReparationRepository.findFirstByFicheAtelierId(ficheAtelierId);
        if (existingExact.isPresent()) {
            OrdreReparation existing = existingExact.get();
            // Les deux entités portent actuellement une référence OneToOne. Maintenir
            // également le côté FicheAtelier, utilisé par les DTOs pour exposer le statut.
            if (ficheAtelier.getOrdreReparation() == null) {
                ficheAtelier.setOrdreReparation(existing);
                ficheAtelierRepository.save(ficheAtelier);
            }
            return existing;
        }
        
        // Le devis prévisionnel sur la fiche atelier n'est plus obligatoire
        List<DevisPrevisionnel> devisList = devisPrevisionnelRepository.findByFicheAtelierIdOrderByDateCreationDesc(ficheAtelierId);

        if (ficheAtelier.getVehicule() == null) {
            throw new RuntimeException("La fiche atelier n'a pas de véhicule associé");
        }
        
        Optional<OrdreReparation> activeOr = ordreReparationRepository.findFirstByVehiculeIdAndStatutNotIn(
                ficheAtelier.getVehicule().getId(), 
                List.of(StatutOrdreReparation.LIVRE, StatutOrdreReparation.FACTURATION, StatutOrdreReparation.PRET_A_LIVRER)
        );
        if (activeOr.isPresent()) {
            OrdreReparation existing = activeOr.get();
            if (existing.getFicheAtelier() != null
                    && !existing.getFicheAtelier().getId().equals(ficheAtelierId)) {
                throw new IllegalStateException(
                        "Un ordre de réparation actif existe déjà pour ce véhicule (" + existing.getNumero()
                                + ") et est lié à une autre fiche atelier.");
            }
            // Réutiliser l'ordre actif non lié (créé par un ancien flux) et réparer
            // les deux références afin que la fiche reflète correctement l'association.
            existing.setFicheAtelier(ficheAtelier);
            ficheAtelier.setOrdreReparation(existing);
            ordreReparationRepository.save(existing);
            ficheAtelierRepository.save(ficheAtelier);
            return existing;
        }

        String numero = documentNumberGeneratorService.generateNextNumber(DocumentType.OR);
        String travauxDemandes = ficheAtelier.getDesignationTravaux();

        OrdreReparation ordreReparation = OrdreReparation.builder()
                .numero(numero)
                .descriptionTravaux(travauxDemandes != null ? travauxDemandes : "")
                .lignesTravaux(syntheseTravaux(travauxDemandes))
                .lignesReception(syntheseReception(ficheAtelier))
                .vehicule(ficheAtelier.getVehicule())
                .client(ficheAtelier.getClient() != null ? ficheAtelier.getClient() : ficheAtelier.getVehicule().getClient())
                .ficheAtelier(ficheAtelier)
                .statut(StatutOrdreReparation.RECEPTION)
                .build();

        OrdreReparation savedOrdre = ordreReparationRepository.save(ordreReparation);
        ficheAtelier.setOrdreReparation(savedOrdre);
        ficheAtelierRepository.save(ficheAtelier);
        
        ficheAtelier.setOrdreReparation(savedOrdre);
        ficheAtelierRepository.save(ficheAtelier);
        
        Client client = clientForOrder(savedOrdre);
        if (client != null && savedOrdre.getVehicule() != null) {
            notificationService.sendInAppNotification(client, "Ordre de réparation créé",
                    "L'ordre de réparation " + savedOrdre.getNumero() + " a été créé pour votre véhicule "
                            + savedOrdre.getVehicule().getImmatriculation() + ".");
            String clientEmail = client.getEmail();
            if (clientEmail != null && !clientEmail.isEmpty()) {
                emailService.sendHtmlEmail(
                        clientEmail,
                        "Votre prise en charge est ouverte · " + savedOrdre.getNumero(),
                        clientEmailTemplateService.ordreCree(client.getFirstName(), savedOrdre.getNumero(),
                                savedOrdre.getVehicule().getImmatriculation())
                );
            }
        }

        // Lier les éventuels devis existants de la fiche atelier à ce nouvel ordre de réparation
        if (devisList != null) {
            for (DevisPrevisionnel d : devisList) {
                if (d.getOrdreReparation() == null) {
                    d.setOrdreReparation(savedOrdre);
                    devisPrevisionnelRepository.save(d);
                }
            }
        }

        agentNotificationService.notifyRoleInGarage(Role.CHEF_ATELIER, savedOrdre.getGarage(),
                "Nouvel Ordre de Réparation",
                "L'ordre de réparation (" + savedOrdre.getNumero() + ") a été généré depuis une fiche atelier.");

        return savedOrdre;
    }

    private Client clientForOrder(OrdreReparation ordre) {
        if (ordre.getClient() != null) return ordre.getClient();
        return ordre.getVehicule() == null ? null : ordre.getVehicule().getClient();
    }

    /**
     * Reprend la désignation des travaux de la fiche atelier d'origine comme unique ligne
     * verrouillée de la section "Travaux demandés" (le chef d'atelier peut ensuite en ajouter
     * d'autres, non verrouillées, mais pas modifier/supprimer celle-ci).
     */
    private List<LigneTravailOrdre> syntheseTravaux(String designationTravaux) {
        ArrayList<LigneTravailOrdre> lignes = new ArrayList<>();
        if (designationTravaux != null && !designationTravaux.isBlank()) {
            lignes.add(LigneTravailOrdre.builder().nom(designationTravaux).verrouille(true).build());
        }
        return lignes;
    }

    /**
     * Reprend les lignes de réception de la fiche atelier d'origine, verrouillées (le chef
     * d'atelier ne peut pas modifier leur désignation ni les supprimer côté UI — il peut
     * seulement ajouter de nouvelles lignes, non verrouillées, via le formulaire de l'ordre
     * de réparation).
     */
    private List<LigneReceptionOrdre> syntheseReception(FicheAtelier ficheAtelier) {
        List<LigneReception> lignesReception = ficheAtelier.getLignesReception();
        if (lignesReception == null || lignesReception.isEmpty()) {
            return new java.util.ArrayList<>();
        }
        return lignesReception.stream()
                .map(l -> LigneReceptionOrdre.builder()
                        .nom(l.getNom())
                        .etat(l.getEtat())
                        .verrouille(true)
                        .build())
                .collect(Collectors.toCollection(ArrayList::new));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByFicheAtelierId(Long ficheAtelierId) {
        if (ordreReparationRepository.existsByFicheAtelierId(ficheAtelierId)) {
            return true;
        }
        FicheAtelier fiche = ficheAtelierRepository.findById(ficheAtelierId).map(GarageAccess::inCurrentGarage).orElse(null);
        if (fiche != null && fiche.getVehicule() != null) {
            return ordreReparationRepository.existsByVehiculeIdAndStatutNotIn(
                fiche.getVehicule().getId(), 
                List.of(StatutOrdreReparation.LIVRE, StatutOrdreReparation.FACTURATION, StatutOrdreReparation.PRET_A_LIVRER)
            );
        }
        return false;
    }

    private void updateBaseStepFields(OrdreReparation ordre, BaseStepDto dto) {
        sn.oas.facturation.features.vehicule.service.VehiculeActivationPolicy.requireActive(ordre.getVehicule());
        verifierTravauxDemandesImmuables(ordre, dto.getDescriptionTravaux(), null);
        if (dto.getStatut() == StatutOrdreReparation.LIVRE) {
            throw new IllegalArgumentException("La livraison doit passer par la restitution du véhicule.");
        }
        if (ordre.getStatut() == StatutOrdreReparation.LIVRE && dto.getStatut() != null) {
            throw new IllegalArgumentException("Un ordre livré ne peut pas revenir à une étape précédente.");
        }
        if (dto.getStatut() != null) verifierTransitionStatut(ordre, dto.getStatut());
        if (dto.getStatut() != null) verifierDiagnosticTermineAvantProgression(ordre, dto.getStatut());
        if (dto.getStatut() == StatutOrdreReparation.ORDRE_DE_TRAVAIL
                && (ordre.getStatut() == null || ordre.getStatut().getEtape() < StatutOrdreReparation.ORDRE_DE_TRAVAIL.getEtape())) {
            verifierProformaAcceptePourPassageOT(ordre);
        }
        if (dto.getNumero() != null) ordre.setNumero(dto.getNumero());
        if (dto.getStatut() != null) ordre.setStatut(dto.getStatut());
        if (dto.getVehiculeId() != null) {
            Vehicule vehicule = vehiculeRepository.findById(dto.getVehiculeId()).orElseThrow(() -> new RuntimeException("Véhicule non trouvé"));
            sn.oas.facturation.features.vehicule.service.VehiculeActivationPolicy.requireActive(vehicule);
            ordre.setVehicule(vehicule);
        }
        ordre.setUpdatedAt(LocalDateTime.now());
    }

    private boolean estOrdreTravailCree(OrdreReparation ordre) {
        return ordreTravailRepository.existsByOrdreReparationId(ordre.getId());
    }

    private void verifierTransitionStatut(OrdreReparation ordre, StatutOrdreReparation nouveau) {
        boolean ordreTravailCree = ordreTravailRepository.existsByOrdreReparationId(ordre.getId());
        if (ordreTravailCree && nouveau.getEtape() < StatutOrdreReparation.ORDRE_DE_TRAVAIL.getEtape()) {
            throw new IllegalArgumentException("Après le passage à l'Ordre de Travail, le retour aux étapes précédentes est interdit. Le proforma reste accessible séparément.");
        }
        if (!ordreTravailCree && nouveau == StatutOrdreReparation.ORDRE_DE_TRAVAIL) {
            throw new IllegalArgumentException("Créez l'Ordre de Travail avant de passer à cette étape.");
        }
    }

    private void verifierDiagnosticTermineAvantProgression(OrdreReparation ordre, StatutOrdreReparation nouveauStatut) {
        StatutOrdreReparation ancien = ordre.getStatut();
        if (nouveauStatut.getEtape() < StatutOrdreReparation.PIECES_MO.getEtape()
                || (ancien != null && ancien.getEtape() >= StatutOrdreReparation.PIECES_MO.getEtape())) return;
        Diagnostic diagnostic = ordre.getDiagnostic();
        boolean hasTechnician = diagnostic != null && ((diagnostic.getTechniciens() != null && !diagnostic.getTechniciens().isEmpty())
                || diagnostic.getTechnicien() != null);
        if (!hasTechnician) {
            throw new IllegalArgumentException("Affectez au moins un technicien au diagnostic avant de passer à l'étape suivante.");
        }
        if (diagnostic.getStatut() != StatutDiagnostic.TERMINE && diagnostic.getStatut() != StatutDiagnostic.VALIDE) {
            throw new IllegalArgumentException("Le diagnostic doit être terminé avant de passer à l'étape suivante.");
        }
    }

    private void verifierTechnicienDuGarage(Technicien technicien, OrdreReparation ordre) {
        Long garageTechId = technicien.getGarage() != null ? technicien.getGarage().getId() : null;
        Long garageOrdreId = ordre.getGarage() != null ? ordre.getGarage().getId() : null;
        if (!Objects.equals(garageTechId, garageOrdreId)) {
            throw new IllegalArgumentException("Le technicien doit appartenir au même garage que l'ordre de réparation.");
        }
    }

    private void verifierEtapeAvantOrdreTravail(OrdreReparation ordre) {
        if (estOrdreTravailCree(ordre)) {
            throw new IllegalArgumentException("Cette étape est verrouillée après le passage à l'Ordre de Travail. Seule la modification du proforma reste autorisée.");
        }
    }

    private void verifierEtapePiecesMoAccessible(OrdreReparation ordre) {
        if (ordre.getStatut() == null || ordre.getStatut().getEtape() < StatutOrdreReparation.PIECES_MO.getEtape()) {
            throw new IllegalArgumentException("Terminez le diagnostic depuis son étape avant de modifier les pièces et la main-d'œuvre.");
        }
    }

    private void verifierProformaAcceptePourPassageOT(OrdreReparation ordre) {
        Proforma proforma = proformaRepository.findByOrdreReparationId(ordre.getId()).orElse(null);
        if (proforma == null || proforma.getStatut() != StatutFacturation.ACCEPTE) {
            throw new IllegalArgumentException("Une proforma doit être validée avant le passage de l'OR à l'Ordre de Travail.");
        }
    }

    private void verifierTravauxDemandesImmuables(OrdreReparation ordre, String description, List<LigneTravailOrdre> lignes) {
        if (description != null && !java.util.Objects.equals(description, ordre.getDescriptionTravaux())) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Les travaux demandés ne peuvent plus être modifiés après la création de l'ordre.");
        }
        if (lignes != null && !java.util.Objects.equals(lignes, ordre.getLignesTravaux())) {
            throw new sn.oas.facturation.shared.exception.BadRequestException(
                    "Les lignes de travaux demandés ne peuvent plus être modifiées après la création de l'ordre.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public StepReceptionResponseDto getStepReception(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Ordre de réparation non trouvé"));
        StepReceptionResponseDto dto = new StepReceptionResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        dto.setHasOrdreTravail(ordreTravailRepository.existsByOrdreReparationId(ordre.getId()));
        dto.setDescriptionTravaux(ordre.getDescriptionTravaux());
        dto.setLignesTravaux(ordre.getLignesTravaux());
        dto.setLignesReception(ordre.getLignesReception());
        dto.setListeDefauts(ordre.getListeDefauts());

        if (ordre.getVehicule() != null) {
            dto.setVehiculeId(ordre.getVehicule().getId());
            VehiculeHeaderDto vDto = new VehiculeHeaderDto();
            vDto.setId(ordre.getVehicule().getId());
            vDto.setImmatriculation(ordre.getVehicule().getImmatriculation());
            vDto.setMarque(ordre.getVehicule().getMarque());
            vDto.setModele(ordre.getVehicule().getModele());
            vDto.setKilometrage(ordre.getVehicule().getKilometrage() != null ? ordre.getVehicule().getKilometrage().intValue() : null);
            if (ordre.getVehicule().getClient() != null) {
                ClientHeaderDto cDto = new ClientHeaderDto();
                cDto.setId(ordre.getVehicule().getClient().getId());
                cDto.setFirstName(ordre.getVehicule().getClient().getFirstName());
                cDto.setLastName(ordre.getVehicule().getClient().getLastName());
                cDto.setPhone(ordre.getVehicule().getClient().getPhone());
                vDto.setClient(cDto);
            }
            dto.setVehicule(vDto);
        }

        if (ordre.getFicheAtelier() != null) {
            dto.setFicheAtelierId(ordre.getFicheAtelier().getId());
            dto.setFicheAtelier(FicheAtelierDetailsResponse.from(ordre.getFicheAtelier()));
            dto.setLignesDefauts(ordre.getFicheAtelier().getLignesDefauts());
        }

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepDiagnosticResponseDto getStepDiagnostic(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StepDiagnosticResponseDto dto = new StepDiagnosticResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        dto.setHasOrdreTravail(ordreTravailRepository.existsByOrdreReparationId(ordre.getId()));
        if (ordre.getVehicule() != null) dto.setVehiculeId(ordre.getVehicule().getId());
        dto.setListeDefauts(ordre.getListeDefauts());

        Diagnostic diagnostic = diagnosticRepository.findByOrdreReparationId(ordre.getId())
                .orElse(ordre.getDiagnostic());

        if (diagnostic != null) {
            DiagnosticSummaryDto diagDto = new DiagnosticSummaryDto();
            diagDto.setId(diagnostic.getId());
            diagDto.setStatut(diagnostic.getStatut() != null ? diagnostic.getStatut().name() : null);
            diagDto.setPannesDetectees(diagnostic.getPannesDetectees());
            diagDto.setObservations(diagnostic.getObservations());
            diagDto.setRecommandations(diagnostic.getRecommandations());
            diagDto.setKilometrage(diagnostic.getKilometrage());
            if (diagnostic.getDateDebut() != null) {
                diagDto.setDateDebut(diagnostic.getDateDebut().toString());
            }
            if (diagnostic.getDateFin() != null) {
                diagDto.setDateFin(diagnostic.getDateFin().toString());
            }

            List<Technicien> techniciensDiagnostic = diagnostic.getTechniciens() != null && !diagnostic.getTechniciens().isEmpty()
                    ? new ArrayList<>(diagnostic.getTechniciens())
                    : (diagnostic.getTechnicien() != null ? List.of(diagnostic.getTechnicien()) : List.of());
            diagDto.setTechnicienIds(techniciensDiagnostic.stream().map(Technicien::getId).toList());
            if (!techniciensDiagnostic.isEmpty()) {
                Technicien t = techniciensDiagnostic.get(0);
                diagDto.setTechnicienId(t.getId());
                String prenom = t.getFirstName() != null ? t.getFirstName() : "";
                String nom = t.getLastName() != null ? t.getLastName() : "";
                String full = (prenom + " " + nom).trim();
                diagDto.setTechnicienNom(full.isEmpty() ? t.getUsername() : full);
            }

            // Remarques de diagnostic
            List<RemarqueDiagnostic> rems = remarqueDiagnosticRepository.findByOrdreReparationIdOrderByCreatedAtDesc(ordre.getId());
            if ((rems == null || rems.isEmpty()) && diagnostic.getRemarques() != null) {
                rems = diagnostic.getRemarques();
            }
            if (rems != null) {
                List<RemarqueDiagnosticDto> remDtos = rems.stream().map(r -> {
                    RemarqueDiagnosticDto rDto = new RemarqueDiagnosticDto();
                    rDto.setId(r.getId());
                    rDto.setTexte(r.getContenu());
                    rDto.setContenu(r.getContenu());
                    if (r.getTechnicien() != null) {
                        rDto.setTechnicienId(r.getTechnicien().getId());
                        String p = r.getTechnicien().getFirstName() != null ? r.getTechnicien().getFirstName() : "";
                        String n = r.getTechnicien().getLastName() != null ? r.getTechnicien().getLastName() : "";
                        String f = (p + " " + n).trim();
                        rDto.setTechnicienNom(f.isEmpty() ? r.getTechnicien().getUsername() : f);
                    }
                    if (r.getCreatedAt() != null) {
                        rDto.setCreatedAt(r.getCreatedAt().toString());
                    }
                    return rDto;
                }).collect(Collectors.toList());
                diagDto.setRemarques(remDtos);
            }

            // Pièces jointes de diagnostic
            List<PieceJointeDiagnostic> pjs = pieceJointeDiagnosticRepository.findByDiagnosticOrdreReparationIdOrderByCreatedAtDesc(ordre.getId());
            if ((pjs == null || pjs.isEmpty()) && diagnostic.getPiecesJointes() != null) {
                pjs = diagnostic.getPiecesJointes();
            }
            if (pjs != null) {
                List<PieceJointeDiagnosticDto> pjDtos = pjs.stream().map(p -> {
                    PieceJointeDiagnosticDto pDto = new PieceJointeDiagnosticDto();
                    pDto.setId(p.getId());
                    pDto.setUrl(p.getUrl());
                    pDto.setType(p.getType() != null ? p.getType().name() : null);
                    pDto.setRemarque(p.getRemarque());
                    if (p.getTechnicien() != null) {
                        String pre = p.getTechnicien().getFirstName() != null ? p.getTechnicien().getFirstName() : "";
                        String last = p.getTechnicien().getLastName() != null ? p.getTechnicien().getLastName() : "";
                        String f = (pre + " " + last).trim();
                        pDto.setTechnicienNom(f.isEmpty() ? p.getTechnicien().getUsername() : f);
                    }
                    if (p.getCreatedAt() != null) {
                        pDto.setCreatedAt(p.getCreatedAt().toString());
                    }
                    return pDto;
                }).collect(Collectors.toList());
                diagDto.setPiecesJointes(pjDtos);
            }

            dto.setDiagnostic(diagDto);

            List<TechnicienDto> techDtos = new ArrayList<>();
            for (Technicien t : techniciensDiagnostic) {
                TechnicienDto tDto = new TechnicienDto();
                tDto.setId(t.getId());
                tDto.setNom(t.getLastName());
                tDto.setPrenom(t.getFirstName());
                tDto.setTelephone(t.getPhone());
                tDto.setSpecialite(t.getSpecialite() != null ? t.getSpecialite().name() : null);
                techDtos.add(tDto);
            }
            dto.setTechniciensAssocies(techDtos);
        } else {
            dto.setTechniciensAssocies(new ArrayList<>());
        }

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepPiecesMoResponseDto getStepPiecesMo(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StepPiecesMoResponseDto dto = new StepPiecesMoResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        dto.setHasOrdreTravail(ordreTravailRepository.existsByOrdreReparationId(ordre.getId()));
        if (ordre.getVehicule() != null) dto.setVehiculeId(ordre.getVehicule().getId());
        Client client = ordre.getClient() != null ? ordre.getClient()
                : (ordre.getVehicule() != null ? ordre.getVehicule().getClient() : null);
        dto.setTauxRemiseClient(tauxRemiseClientApplicable(client));
        
        dto.setLignesOrdreReparationPieces(sn.oas.facturation.shared.OrdreAffichageLignes.plusRecentesEnPremier(
                ordre.getLignesOrdreReparationPieces(), sn.oas.facturation.features.ordreReparation.data.entity.LigneOrdreReparationPiece::getId)
                .stream().map(ligne -> {
            LignePieceOrdreDto ligneDto = new LignePieceOrdreDto();
            ligneDto.setId(ligne.getId());
            ligneDto.setQuantite(ligne.getQuantite());
            ligneDto.setPrix(ligne.getPrix());
            ligneDto.setDateHeureSaisie(ligne.getDateHeureSaisie());
            ligneDto.setTauxRemise(ligne.getTauxRemise() != null ? ligne.getTauxRemise().doubleValue() : 0.0);
            ligneDto.setIsCustom(ligne.getIsCustom());
            ligneDto.setDesignationPds(ligne.getDesignationPds());
            if (ligne.getPiece() != null) {
                ligneDto.setPieceId(ligne.getPiece().getId());
                PieceSummaryDto pieceDto = new PieceSummaryDto();
                pieceDto.setId(ligne.getPiece().getId());
                pieceDto.setReference(ligne.getPiece().getReference());
                pieceDto.setDesignation(ligne.getPiece().getDesignation());
                pieceDto.setType(ligne.getPiece().getType() != null ? ligne.getPiece().getType().name() : null);
                pieceDto.setStockMagasin(ligne.getPiece().getStockMagasin());
                pieceDto.setPrixUnitaire(ligne.getPiece().getPrixUnitaire());
                ligneDto.setPiece(pieceDto);
            }
            return ligneDto;
        }).collect(Collectors.toList()));

        dto.setLignesOrdreReparationMainDoeuvres(ordre.getLignesOrdreReparationMainDoeuvres().stream().map(ligne -> {
            LigneMoOrdreDto ligneDto = new LigneMoOrdreDto();
            ligneDto.setId(ligne.getId());
            ligneDto.setHeures(ligne.getNbreHeure());
            ligneDto.setPrix(ligne.getPrix());
            ligneDto.setTauxRemise(ligne.getTauxRemise() != null ? ligne.getTauxRemise().doubleValue() : 0.0);
            ligneDto.setDateHeureSaisie(ligne.getDateHeureSaisie());
            if (ligne.getMainDoeuvre() != null) {
                ligneDto.setDescription(ligne.getMainDoeuvre().getDescription());
            }
            return ligneDto;
        }).collect(Collectors.toList()));

        return dto;
    }

    private double tauxRemiseClientApplicable(Client client) {
        if (client == null || client.getMontantRemise() == null) return 0.0;
        return Math.max(0, Math.min(100, client.getMontantRemise()));
    }

    @Override
    @Transactional
    public StepProformaResponseDto getStepProforma(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        if (ordre.getStatut() == StatutOrdreReparation.PROFORMA
                && ordre.getProforma() != null
                && !Boolean.TRUE.equals(ordre.getProforma().getVisibleClient())) {
            envoyerProformaAutomatique(ordre);
        }
        StepProformaResponseDto dto = new StepProformaResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        dto.setHasOrdreTravail(ordreTravailRepository.existsByOrdreReparationId(ordre.getId()));
        dto.setUpdatedAt(ordre.getUpdatedAt());
        dto.setDateCreation(ordre.getDateCreation());
        if (ordre.getVehicule() != null) {
            dto.setVehiculeId(ordre.getVehicule().getId());
            VehiculeHeaderDto vDto = new VehiculeHeaderDto();
            vDto.setId(ordre.getVehicule().getId());
            vDto.setImmatriculation(ordre.getVehicule().getImmatriculation());
            vDto.setMarque(ordre.getVehicule().getMarque());
            vDto.setModele(ordre.getVehicule().getModele());
            vDto.setKilometrage(ordre.getVehicule().getKilometrage() != null ? ordre.getVehicule().getKilometrage().intValue() : 0);
            Client clientProforma = ordre.getProforma() != null ? ordre.getProforma().getClient() : null;
            if (clientProforma == null) clientProforma = ordre.getClient();
            if (clientProforma == null) clientProforma = ordre.getVehicule().getClient();
            if (clientProforma != null) {
                ClientHeaderDto cDto = new ClientHeaderDto();
                cDto.setId(clientProforma.getId());
                cDto.setFirstName(clientProforma.getFirstName());
                cDto.setLastName(clientProforma.getLastName());
                cDto.setPhone(clientProforma.getPhone());
                cDto.setEmail(clientProforma.getEmail());
                vDto.setClient(cDto);
            }
            dto.setVehicule(vDto);
        }
        if (ordre.getDiagnostic() != null) {
            StepProformaResponseDto.DiagnosticDto dDto = new StepProformaResponseDto.DiagnosticDto();
            dDto.setKilometrage(ordre.getDiagnostic().getKilometrage());
            dto.setDiagnostic(dDto);
        }
        if (ordre.getProforma() != null){
            ProformaSummaryDto proformaDto = new ProformaSummaryDto();
            proformaDto.setId(ordre.getProforma().getId());
            proformaDto.setNumero(ordre.getProforma().getNumero());
            proformaDto.setVisibleClient(Boolean.TRUE.equals(ordre.getProforma().getVisibleClient()));
            proformaDto.setDateCreation(ordre.getProforma().getDateCreation());
            proformaDto.setStatut(ordre.getProforma().getStatut() != null ? ordre.getProforma().getStatut().name() : null);
            proformaDto.setMontantHT(ordre.getProforma().getMontantHT() != null ? ordre.getProforma().getMontantHT().doubleValue() : 0.0);
            proformaDto.setMontantTVA(ordre.getProforma().getMontantTVA() != null ? ordre.getProforma().getMontantTVA().doubleValue() : 0.0);
            proformaDto.setMontantTTC(ordre.getProforma().calculerMontantTtcAvecTimbre().doubleValue());
            proformaDto.setMontantTimbre(ordre.getProforma().getMontantTimbre() != null ? ordre.getProforma().getMontantTimbre().doubleValue() : 0.0);
            proformaDto.setTimbreFiscalRate(ordre.getProforma().getTimbreFiscalRate() != null ? ordre.getProforma().getTimbreFiscalRate().doubleValue() : null);
            proformaDto.setMontantTotal(ordre.getProforma().getMontantTotal() != null ? ordre.getProforma().getMontantTotal().doubleValue() : proformaDto.getMontantTTC());
            proformaDto.setTauxRemiseClient(ordre.getProforma().getTauxRemiseClient() != null ? ordre.getProforma().getTauxRemiseClient().doubleValue() : 0.0);
            proformaDto.setMontantRemiseClient(ordre.getProforma().getMontantRemiseClient() != null ? ordre.getProforma().getMontantRemiseClient().doubleValue() : 0.0);
            
            proformaDto.setLignesPieces(sn.oas.facturation.shared.OrdreAffichageLignes.plusRecentesEnPremier(
                    ordre.getProforma().getLignesFacturationPieces(), sn.oas.facturation.features.facturation.data.entity.LigneFacturationPiece::getId)
                    .stream().map(ligne -> {
                LigneProformaPieceDto ligneDto = new LigneProformaPieceDto();
                ligneDto.setId(ligne.getId());
                ligneDto.setNom(ligne.getIsCustom() != null && ligne.getIsCustom() ? ligne.getDesignationPds() : (ligne.getPiece() != null ? ligne.getPiece().getDesignation() : "Pièce"));
                ligneDto.setQuantite(ligne.getQuantite());
                ligneDto.setPrix(ligne.getPrix() != null ? ligne.getPrix().doubleValue() : 0.0);
                ligneDto.setTauxRemise(ligne.getTauxRemise() != null ? ligne.getTauxRemise().doubleValue() : 0.0);
                ligneDto.setDateHeureSaisie(ligne.getDateHeureSaisie());
                double brut = ligne.getPrix() != null && ligne.getQuantite() != null ? ligne.getPrix().doubleValue() * ligne.getQuantite() : 0.0;
                ligneDto.setMontantTotal(Math.round(brut * (1 - ligneDto.getTauxRemise() / 100.0) * 100.0) / 100.0);
                ligneDto.setIsCustom(ligne.getIsCustom());
                ligneDto.setType(ligne.getPiece() != null && ligne.getPiece().getType() != null ? ligne.getPiece().getType().name() : null);
                return ligneDto;
            }).collect(Collectors.toList()));
            
            proformaDto.setLignesMainDoeuvres(ordre.getProforma().getLignesFacturationMainDoeuvres().stream().map(ligne -> {
                LigneProformaMoDto ligneDto = new LigneProformaMoDto();
                ligneDto.setId(ligne.getId());
                ligneDto.setNom(ligne.getMainDoeuvre() != null ? ligne.getMainDoeuvre().getDescription() : "Main d'œuvre");
                ligneDto.setNbreHeure(ligne.getNbreHeure());
                ligneDto.setTarifHoraire(ligne.getTarifHoraire() != null ? ligne.getTarifHoraire().doubleValue() : 0.0);
                ligneDto.setTauxRemise(ligne.getTauxRemise() != null ? ligne.getTauxRemise().doubleValue() : 0.0);
                ligneDto.setDateHeureSaisie(ligne.getDateHeureSaisie());
                double brut = ligne.getTarifHoraire() != null && ligne.getNbreHeure() != null ? ligne.getTarifHoraire().doubleValue() * ligne.getNbreHeure() : 0.0;
                ligneDto.setMontantTotal(Math.round(brut * (1 - ligneDto.getTauxRemise() / 100.0) * 100.0) / 100.0);
                return ligneDto;
            }).collect(Collectors.toList()));
            
            dto.setProforma(proformaDto);
        }

        ordreTravailRepository.findByOrdreReparationId(ordre.getId()).ifPresent(ot -> {
            dto.setOrdreTravailId(ot.getId());
            dto.setOrdreTravailNumero(ot.getNumero());
        });

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepOrdreTravailResponseDto getStepOrdreTravail(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new sn.oas.facturation.shared.exception.ResourceNotFoundException("Ordre de réparation non trouvé avec l'id : " + id));

        StepOrdreTravailResponseDto dto = new StepOrdreTravailResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        dto.setEtape(ordre.getStatut() != null ? ordre.getStatut().getEtape() : null);
        if (ordre.getVehicule() != null) {
            dto.setVehiculeId(ordre.getVehicule().getId());
            VehiculeHeaderDto vDto = new VehiculeHeaderDto();
            vDto.setId(ordre.getVehicule().getId());
            vDto.setImmatriculation(ordre.getVehicule().getImmatriculation());
            vDto.setMarque(ordre.getVehicule().getMarque());
            vDto.setModele(ordre.getVehicule().getModele());
            vDto.setKilometrage(ordre.getVehicule().getKilometrage() != null ? ordre.getVehicule().getKilometrage().intValue() : 0);
            dto.setVehicule(vDto);
        }
        if (ordre.getClient() != null) {
            ClientHeaderDto cDto = new ClientHeaderDto();
            cDto.setId(ordre.getClient().getId());
            cDto.setFirstName(ordre.getClient().getFirstName());
            cDto.setLastName(ordre.getClient().getLastName());
            cDto.setPhone(ordre.getClient().getPhone());
            dto.setClient(cDto);
        }

        if (ordre.getProforma() != null) {
            Proforma p = ordre.getProforma();
            ProformaSummaryDto proformaDto = new ProformaSummaryDto();
            proformaDto.setId(p.getId());
            proformaDto.setNumero(p.getNumero());
            proformaDto.setStatut(p.getStatut() != null ? p.getStatut().name() : null);
            proformaDto.setMontantHT(p.getMontantHT() != null ? p.getMontantHT().doubleValue() : 0.0);
            proformaDto.setMontantTVA(p.getMontantTVA() != null ? p.getMontantTVA().doubleValue() : 0.0);
            proformaDto.setMontantTTC(p.calculerMontantTtcAvecTimbre().doubleValue());
            proformaDto.setMontantTimbre(p.getMontantTimbre() != null ? p.getMontantTimbre().doubleValue() : 0.0);
            proformaDto.setTimbreFiscalRate(p.getTimbreFiscalRate() != null ? p.getTimbreFiscalRate().doubleValue() : null);
            proformaDto.setMontantTotal(p.getMontantTotal() != null ? p.getMontantTotal().doubleValue() : proformaDto.getMontantTTC());
            dto.setProforma(proformaDto);
        }

        ordreTravailRepository.findByOrdreReparationId(ordre.getId()).ifPresent(ot -> {
            dto.setOrdreTravailId(ot.getId());
            dto.setOrdreTravailNumero(ot.getNumero());
            dto.setOrdreTravailStatut(ot.getStatut() != null ? ot.getStatut().name() : null);
            dto.setOrdreTravailEtape(ot.getStatut() != null ? ot.getStatut().getEtape() : null);
            dto.setOrdreTravail(OrdreTravailResponseDto.from(ot));
        });

        dto.setDateCreation(ordre.getDateCreation());
        dto.setUpdatedAt(ordre.getUpdatedAt());

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepApprovisionnementResponseDto getStepApprovisionnement(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StepApprovisionnementResponseDto dto = new StepApprovisionnementResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        if (ordre.getVehicule() != null) dto.setVehiculeId(ordre.getVehicule().getId());

        Proforma proforma = ordre.getProforma();
        if (proforma == null) {
            proforma = proformaRepository.findByOrdreReparationId(id).orElse(null);
        }

        // Récupération des bons de commande liés
        Long vehiculeId = ordre.getVehicule() != null ? ordre.getVehicule().getId() : null;
        // 1. Récupérer uniquement les bons de commande liés directement à cet Ordre de Réparation
        List<BonDeCommande> bdcList = bonDeCommandeRepository.findByOrdreReparationId(id);

        // 2. Ajouter le BDC du proforma s'il existe et n'est pas déjà dans la liste
        if (proforma != null && proforma.getBonDeCommande() != null) {
            BonDeCommande proformaBdc = proforma.getBonDeCommande();
            if (bdcList.stream().noneMatch(b -> b.getId().equals(proformaBdc.getId()))) {
        bdcList.add(proformaBdc);
    }
}
        List<StepApprovisionnementResponseDto.BonCommandeSummaryDto> bdcDtos = new ArrayList<>();
        if (bdcList != null) {
            for (BonDeCommande bc : bdcList) {
                String fournisseurNom = null;
                if (bc.getFournisseur() != null) {
                    Fournisseur f = bc.getFournisseur();
                    if (f.getNom() != null && !f.getNom().isBlank()) {
                        fournisseurNom = f.getNom();
                    }
                }
                double montant = bc.getMontantTTC() != null ? bc.getMontantTTC().doubleValue()
                        : (bc.getMontantHT() != null ? bc.getMontantHT().doubleValue() : 0.0);

                List<StepApprovisionnementResponseDto.PieceBonCommandeDto> piecesBdc = new ArrayList<>();
                int totalQuantitePieces = 0;
                if (bc.getLignes() != null) {
                    for (LigneBonDeCommandePiece l : bc.getLignes()) {
                        int qte = l.getQuantite() != null ? l.getQuantite() : 0;
                        totalQuantitePieces += qte;
                        String ref = l.getPieceDetachee() != null ? l.getPieceDetachee().getReference() : l.getReferencePds();
                        String des = l.getPieceDetachee() != null ? l.getPieceDetachee().getDesignation() : l.getDesignationPds();
                        Long pId = l.getPieceDetachee() != null ? l.getPieceDetachee().getId() : null;
                        double pu = l.getPrixUnitaire() != null ? l.getPrixUnitaire().doubleValue() : 0.0;
                        double mt = l.getMontant() != null ? l.getMontant().doubleValue() : (qte * pu);

                        piecesBdc.add(StepApprovisionnementResponseDto.PieceBonCommandeDto.builder()
                                .ligneId(l.getId())
                                .pieceId(pId)
                                .reference(ref)
                                .designation(des != null ? des : "Pièce")
                                .quantite(qte)
                                .quantiteRecue(l.getQuantiteRecue() != null ? l.getQuantiteRecue() : 0)
                                .prixUnitaire(pu)
                                .montantTotal(mt)
                                .build());
                    }
                }

                bdcDtos.add(StepApprovisionnementResponseDto.BonCommandeSummaryDto.builder()
                        .id(bc.getId())
                        .numero(bc.getNumero())
                        .reference(bc.getNumero())
                        .fournisseurNom(fournisseurNom)
                        .montantTotal(montant)
                        .statut(bc.getStatut() != null ? bc.getStatut().name() : null)
                        .dateCommande(bc.getDateCommande())
                        .nombrePieces(totalQuantitePieces)
                        .pieces(piecesBdc)
                        .build());
            }
        }

        dto.setBonsDeCommande(bdcDtos);
        dto.setHasBonDeCommande(!bdcDtos.isEmpty());

        if (proforma != null) {
            dto.setProformaId(proforma.getId());
            dto.setProformaNumero(proforma.getNumero());

            List<StepApprovisionnementResponseDto.PieceApprovisionnementDto> piecesDto = new ArrayList<>();
            if (proforma.getLignesFacturationPieces() != null) {
                for (LigneFacturationPiece lp : proforma.getLignesFacturationPieces()) {
                    boolean isCustom = Boolean.TRUE.equals(lp.getIsCustom()) || lp.getPiece() == null;
                    if (isCustom || lp.getPiece() == null) {
                        // On ignore les pièces custom (PDS) ou hors catalogue
                        continue;
                    }

                    PieceDetache piece = lp.getPiece();
                    String type = piece.getType() != null ? piece.getType().name() : (piece instanceof PDP ? "PDP" : "");
                    if (!"PDP".equalsIgnoreCase(type) && !(piece instanceof PDP)) {
                        // On ne traite que les PDP (Pièces Détachées Principales / Magasin)
                        continue;
                    }

                    int qteDemandee = lp.getQuantite() != null ? lp.getQuantite() : 0;
                    double stockMagasin = piece.getStockMagasin() != null ? piece.getStockMagasin() : 0.0;
                    double stockAtelier = piece.getStockAtelier() != null ? piece.getStockAtelier() : 0.0;

                    // Uniquement ce qui est manquant en stock magasin
                    if (stockMagasin >= qteDemandee) {
                        continue;
                    }

                    double manque = qteDemandee - stockMagasin;
                    double diffStock = stockMagasin - qteDemandee;
                    double prix = lp.getPrix() != null ? lp.getPrix().doubleValue() : 0.0;
                    if (prix == 0.0 && piece.getPrixUnitaire() != null) {
                        prix = piece.getPrixUnitaire();
                    }

                    // Calcul de la quantité commandée et reçue à partir des bons de commande réels
                    int totalQteCommandee = 0;
                    int totalQteRecue = 0;
                    if (bdcList != null) {
                        for (BonDeCommande bc : bdcList) {
                            if (bc.getStatut() == StatutBonCommande.ANNULE) {
                                continue;
                            }
                            if (bc.getLignes() != null) {
                                for (LigneBonDeCommandePiece l : bc.getLignes()) {
                                    boolean match = false;
                                    if (l.getPieceDetachee() != null && piece.getId() != null && piece.getId().equals(l.getPieceDetachee().getId())) {
                                        match = true;
                                    } else if (piece.getReference() != null && !piece.getReference().isBlank()) {
                                        String bdcRef = l.getPieceDetachee() != null ? l.getPieceDetachee().getReference() : l.getReferencePds();
                                        if (piece.getReference().equalsIgnoreCase(bdcRef)) {
                                            match = true;
                                        }
                                    }
                                    if (match) {
                                        totalQteCommandee += (l.getQuantite() != null ? l.getQuantite() : 0);
                                        totalQteRecue += (l.getQuantiteRecue() != null ? l.getQuantiteRecue() : 0);
                                    }
                                }
                            }
                        }
                    }

                    piecesDto.add(StepApprovisionnementResponseDto.PieceApprovisionnementDto.builder()
                            .ligneId(lp.getId())
                            .pieceId(piece.getId())
                            .reference(piece.getReference())
                            .designation(piece.getDesignation() != null ? piece.getDesignation() : "Pièce")
                            .type("PDP")
                            .isCustom(false)
                            .quantiteDemandee(qteDemandee)
                            .stockMagasin(stockMagasin)
                            .stockAtelier(stockAtelier)
                            .quantiteCommande(totalQteCommandee)
                            .quantiteRecue(totalQteRecue)
                            .quantiteManquante(manque)
                            .differenceStock(diffStock)
                            .isManquant(true)
                            .prixUnitaire(prix)
                            .montantTotal(qteDemandee * prix)
                            .build());
                }
            }
            dto.setPiecesManquantesProforma(piecesDto);
        }

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepBonSortieResponseDto getStepBonSortie(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StepBonSortieResponseDto dto = new StepBonSortieResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        if (ordre.getVehicule() != null) dto.setVehiculeId(ordre.getVehicule().getId());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepAssignationResponseDto getStepAssignation(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StepAssignationResponseDto dto = new StepAssignationResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        if (ordre.getVehicule() != null) dto.setVehiculeId(ordre.getVehicule().getId());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepReparationResponseDto getStepReparation(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StepReparationResponseDto dto = new StepReparationResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        if (ordre.getVehicule() != null) dto.setVehiculeId(ordre.getVehicule().getId());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepBLResponseDto getStepBL(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StepBLResponseDto dto = new StepBLResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        dto.setEtape(ordre.getStatut() != null ? ordre.getStatut().getEtape() : null);

        if (ordre.getVehicule() != null) {
            Vehicule v = ordre.getVehicule();
            dto.setVehiculeId(v.getId());
            dto.setImmatriculation(v.getImmatriculation());
            dto.setMarque(v.getMarque());
            dto.setModele(v.getModele());
        }

        Client clientPourFacture = ordre.getClient() != null ? ordre.getClient()
                : ordre.getVehicule() != null ? ordre.getVehicule().getClient() : null;
        if (clientPourFacture != null) {
            dto.setClientId(clientPourFacture.getId());
            dto.setClientNom(((clientPourFacture.getFirstName() != null ? clientPourFacture.getFirstName() : "") + " "
                    + (clientPourFacture.getLastName() != null ? clientPourFacture.getLastName() : "")).trim());
            dto.setClientTelephone(clientPourFacture.getPhone());
        }

        var proformaPourTva = ordre.getProforma();
        Boolean tvaApplicable = proformaPourTva == null || proformaPourTva.getTvaApplicable() == null
                ? proformaPourTva == null || proformaPourTva.getMontantTVA() == null || proformaPourTva.getMontantTVA().signum() <= 0
                : proformaPourTva.getTvaApplicable();
        dto.setTvaApplicable(tvaApplicable);

        BonDeLivraison bl = bonDeLivraisonRepository.findByOrdreReparationId(ordre.getId()).orElse(null);
        if (bl != null) {
            dto.setHasBonDeLivraison(true);
            Long fId = bl.getFacture() != null ? bl.getFacture().getId() : null;
            String fNum = bl.getFacture() != null ? bl.getFacture().getNumero() : null;

            dto.setBonDeLivraison(StepBLResponseDto.BonDeLivraisonSummaryDto.builder()
                    .id(bl.getId())
                    .numero(bl.getNumero())
                    .dateCreation(bl.getDateCreation())
                    .statut(bl.getStatut() != null ? bl.getStatut().name() : null)
                    .remarque(bl.getRemarque())
                    .montantHT(bl.getMontantHT() != null ? bl.getMontantHT().doubleValue() : 0.0)
                    .montantTVA(bl.getMontantTVA() != null ? bl.getMontantTVA().doubleValue() : 0.0)
                    .montantTTC(bl.getMontantTTC() != null ? bl.getMontantTTC().doubleValue() : 0.0)
                    .tvaApplicable(bl.getTvaApplicable())
                    .factureId(fId)
                    .factureNumero(fNum)
                    .noteDePrixId(bl.getNoteDePrix() != null ? bl.getNoteDePrix().getId() : null)
                    .noteDePrixNumero(bl.getNoteDePrix() != null ? bl.getNoteDePrix().getNumero() : null)
                    .build());

            dto.setMontantHT(bl.getMontantHT() != null ? bl.getMontantHT().doubleValue() : 0.0);
            dto.setMontantTVA(bl.getMontantTVA() != null ? bl.getMontantTVA().doubleValue() : 0.0);
            dto.setMontantTTC(bl.getMontantTTC() != null ? bl.getMontantTTC().doubleValue() : 0.0);
            dto.setMontantTotal(bl.getMontantTotal() != null ? bl.getMontantTotal().doubleValue() : 0.0);
            if (bl.getTvaApplicable() != null) {
                dto.setTvaApplicable(bl.getTvaApplicable());
            }

            double ht = dto.getMontantHT() != null ? dto.getMontantHT() : 0.0;
            double tva = dto.getMontantTVA() != null ? dto.getMontantTVA() : 0.0;
            dto.setTvaRate((ht > 0) ? Math.round((tva / ht * 100.0) * 100.0) / 100.0 : 18.0);

            List<ProformaDetailsResponseDto.LignePieceResponseDto> piecesDto = new ArrayList<>();
            if (bl.getLignesFacturationPieces() != null) {
                for (LigneFacturationPiece lp : bl.getLignesFacturationPieces()) {
                    PieceDetache piece = lp.getPiece();
                    String pieceType = piece != null && piece.getType() != null ? piece.getType().name()
                            : (piece instanceof PDP ? "PDP" : (piece instanceof PDG ? "PDG" : "PDS"));
                    boolean isCustom = "PDS".equalsIgnoreCase(pieceType) || piece == null || Boolean.TRUE.equals(lp.getIsCustom());
                    Double prixCatalogue = piece != null && piece.getPrixUnitaire() != null ? piece.getPrixUnitaire() : null;
                    Double prixUnitaire = lp.getPrix() != null ? lp.getPrix().doubleValue() : (prixCatalogue != null ? prixCatalogue : 0.0);
                    Double tauxRemise = lp.getTauxRemise() != null ? lp.getTauxRemise().doubleValue() : 0.0;
                    int qte = lp.getQuantite() != null ? lp.getQuantite() : 1;
                    double brut = prixUnitaire * qte;
                    double total = brut * (1.0 - tauxRemise / 100.0);

                    piecesDto.add(ProformaDetailsResponseDto.LignePieceResponseDto.builder()
                            .id(lp.getId())
                            .pieceId(piece != null ? piece.getId() : null)
                            .type(pieceType)
                            .referencePiece(piece != null ? piece.getReference() : null)
                            .designationPiece(piece != null ? piece.getDesignation() : lp.getDesignationPds())
                            .designationPds(isCustom ? lp.getDesignationPds() : null)
                            .isCustom(isCustom)
                            .quantite(qte)
                            .prix(prixUnitaire)
                            .prixCatalogue(prixCatalogue)
                            .montantTotal(total)
                            .tauxRemise(tauxRemise)
                            .dateHeureSaisie(lp.getDateHeureSaisie())
                            .build());
                }
            }
            dto.setLignesPieces(piecesDto);

            List<ProformaDetailsResponseDto.LigneMainDoeuvreResponseDto> moDto = new ArrayList<>();
            if (bl.getLignesFacturationMainDoeuvres() != null) {
                for (LigneFacturationMainDoeuvre lmo : bl.getLignesFacturationMainDoeuvres()) {
                    MainDoeuvre mo = lmo.getMainDoeuvre();
                    String desc = mo != null ? mo.getDescription() : "Main d'œuvre";
                    double tarif = lmo.getTarifHoraire() != null ? lmo.getTarifHoraire().doubleValue() : 0.0;
                    double heures = lmo.getNbreHeure() != null ? lmo.getNbreHeure().doubleValue() : 1.0;
                    Double tauxRemise = lmo.getTauxRemise() != null ? lmo.getTauxRemise().doubleValue() : 0.0;
                    double brut = tarif * heures;
                    double total = brut * (1.0 - tauxRemise / 100.0);

                    moDto.add(ProformaDetailsResponseDto.LigneMainDoeuvreResponseDto.builder()
                            .id(lmo.getId())
                            .mainDoeuvreId(mo != null ? mo.getId() : null)
                            .descriptionMainDoeuvre(desc)
                            .nbreHeure(heures)
                            .tarifHoraire(tarif)
                            .montantTotal(total)
                            .tauxRemise(tauxRemise)
                            .dateHeureSaisie(lmo.getDateHeureSaisie())
                            .build());
                }
            }
            dto.setLignesMainDoeuvres(moDto);
        } else {
            dto.setHasBonDeLivraison(false);
            BonDeSortie bs = ordre.getBonDeSortie();
            if (bs != null) {
                List<ProformaDetailsResponseDto.LignePieceResponseDto> piecesDto = new ArrayList<>();
                if (bs.getLignesBonDeSortiePieces() != null) {
                    for (LigneBonDeSortiePiece lp : bs.getLignesBonDeSortiePieces()) {
                        PieceDetache piece = lp.getPiece();
                        String pieceType = piece != null && piece.getType() != null ? piece.getType().name()
                                : (piece instanceof PDP ? "PDP" : (piece instanceof PDG ? "PDG" : "PDS"));
                        boolean isCustom = "PDS".equalsIgnoreCase(pieceType) || piece == null;
                        Double prixCatalogue = piece != null && piece.getPrixUnitaire() != null ? piece.getPrixUnitaire() : null;
                        Double prixUnitaire = lp.getPrix() != null ? lp.getPrix().doubleValue() : (prixCatalogue != null ? prixCatalogue : 0.0);
                        Double tauxRemise = lp.getTauxRemise() != null ? lp.getTauxRemise().doubleValue() : 0.0;
                        int qte = lp.getQuantite() != null ? lp.getQuantite() : 1;
                        double brut = prixUnitaire * qte;
                        double total = lp.getMontantTotal() != null ? lp.getMontantTotal().doubleValue() : (brut * (1.0 - tauxRemise / 100.0));

                        piecesDto.add(ProformaDetailsResponseDto.LignePieceResponseDto.builder()
                                .id(lp.getId())
                                .pieceId(piece != null ? piece.getId() : null)
                                .type(pieceType)
                                .referencePiece(piece != null ? piece.getReference() : null)
                                .designationPiece(piece != null ? piece.getDesignation() : lp.getDesignation())
                                .designationPds(isCustom ? lp.getDesignation() : null)
                                .isCustom(isCustom)
                                .quantite(qte)
                                .prix(prixUnitaire)
                                .prixCatalogue(prixCatalogue)
                                .montantTotal(total)
                                .tauxRemise(tauxRemise)
                                .dateHeureSaisie(lp.getDateHeureSaisie())
                                .build());
                    }
                }
                dto.setLignesPieces(piecesDto);

                List<ProformaDetailsResponseDto.LigneMainDoeuvreResponseDto> moDto = new ArrayList<>();
                if (bs.getLignesBonDeSortieMainDoeuvres() != null) {
                    for (LigneBonDeSortieMainDoeuvre lmo : bs.getLignesBonDeSortieMainDoeuvres()) {
                        MainDoeuvre mo = lmo.getMainDoeuvre();
                        String desc = lmo.getDescription() != null ? lmo.getDescription()
                                : (mo != null ? mo.getDescription() : "Main d'œuvre");
                        double tarif = lmo.getTarifHoraire() != null ? lmo.getTarifHoraire().doubleValue() : 0.0;
                        double heures = lmo.getNbreHeure() != null ? lmo.getNbreHeure().doubleValue() : 1.0;
                        Double tauxRemise = lmo.getTauxRemise() != null ? lmo.getTauxRemise().doubleValue() : 0.0;
                        double brut = tarif * heures;
                        double total = lmo.getMontantTotal() != null ? lmo.getMontantTotal().doubleValue() : (brut * (1.0 - tauxRemise / 100.0));

                        moDto.add(ProformaDetailsResponseDto.LigneMainDoeuvreResponseDto.builder()
                                .id(lmo.getId())
                                .mainDoeuvreId(mo != null ? mo.getId() : null)
                                .descriptionMainDoeuvre(desc)
                                .nbreHeure(heures)
                                .tarifHoraire(tarif)
                                .montantTotal(total)
                                .tauxRemise(tauxRemise)
                                .dateHeureSaisie(lmo.getDateHeureSaisie())
                                .build());
                    }
                }
                dto.setLignesMainDoeuvres(moDto);
                dto.setMontantHT(bs.getMontantTotal() != null ? bs.getMontantTotal().doubleValue() : 0.0);
                dto.setMontantTotal(bs.getMontantTotal() != null ? bs.getMontantTotal().doubleValue() : 0.0);
            }
        }

        sn.oas.facturation.features.facture.data.entity.Facture facture = (bl != null && bl.getFacture() != null)
                ? bl.getFacture()
                : factureRepository.findFirstByOrdreReparationId(ordre.getId()).orElse(null);
        if (facture != null) {
            FactureSummaryDto fDto = new FactureSummaryDto();
            fDto.setId(facture.getId());
            fDto.setNumero(facture.getNumero());
            if (facture.getClient() != null) {
                fDto.setClient((facture.getClient().getFirstName() != null ? facture.getClient().getFirstName() + " " : "")
                        + (facture.getClient().getLastName() != null ? facture.getClient().getLastName() : ""));
            }
            if (facture.getVehicule() != null) {
                fDto.setVehicule(facture.getVehicule().getImmatriculation() + " ("
                        + facture.getVehicule().getMarque() + " " + facture.getVehicule().getModele() + ")");
            }
            fDto.setStatut(facture.getStatutPaiement() != null ? facture.getStatutPaiement().name() : null);
            fDto.setMontantAPayer(facture.getMontantTotal() != null ? facture.getMontantTotal().doubleValue() : 0.0);
            fDto.setMontantPaye(facture.getMontantPaye() != null ? facture.getMontantPaye().doubleValue() : 0.0);
            fDto.setMontantRestant(facture.getResteAPayer() != null ? facture.getResteAPayer().doubleValue()
                    : facture.getMontantTotal() != null ? facture.getMontantTotal().doubleValue() : null);
            fDto.setTimbreFiscalRate(facture.getTimbreFiscalRate() == null ? null : facture.getTimbreFiscalRate().doubleValue());
            fDto.setMontantTimbre(facture.getMontantTimbre() == null ? 0.0 : facture.getMontantTimbre().doubleValue());
            fDto.setTvaApplicable(facture.getTvaApplicable());
            fDto.setModePaiement(facture.getModePaiement());
            dto.setFacture(fDto);
        }

        NoteDePrix noteDePrix = (bl != null && bl.getNoteDePrix() != null)
                ? bl.getNoteDePrix()
                : noteDePrixRepository.findFirstByOrdreReparationId(ordre.getId()).orElse(null);
        if (noteDePrix != null) {
            dto.setHasNoteDePrix(true);
            dto.setNoteDePrix(StepBLResponseDto.NoteDePrixSummaryDto.builder()
                    .id(noteDePrix.getId())
                    .numero(noteDePrix.getNumero())
                    .dateCreation(noteDePrix.getDateCreation())
                    .statutPaiement(noteDePrix.getStatutPaiement() != null ? noteDePrix.getStatutPaiement().name() : null)
                    .modePaiement(noteDePrix.getModePaiement())
                    .montantTotal(noteDePrix.getMontantTotal() != null ? noteDePrix.getMontantTotal().doubleValue() : 0.0)
                    .montantPaye(noteDePrix.getMontantPaye() != null ? noteDePrix.getMontantPaye().doubleValue() : 0.0)
                    .resteAPayer(noteDePrix.getResteAPayer() != null ? noteDePrix.getResteAPayer().doubleValue()
                            : noteDePrix.getMontantTotal() != null ? noteDePrix.getMontantTotal().doubleValue() : 0.0)
                    .tvaApplicable(noteDePrix.getTvaApplicable())
                    .build());
        }

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepPaiementResponseDto getStepPaiement(Long id) {
        StepBLResponseDto stepBL = getStepBL(id);
        StepPaiementResponseDto dto = new StepPaiementResponseDto();
        org.springframework.beans.BeanUtils.copyProperties(stepBL, dto);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepFacturationResponseDto getStepFacturation(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StepFacturationResponseDto dto = new StepFacturationResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        if (ordre.getVehicule() != null) dto.setVehiculeId(ordre.getVehicule().getId());

        Facture facture = factureRepository.findFirstByOrdreReparationId(ordre.getId()).orElse(null);
        if (facture == null) {
            BonDeLivraison bl = bonDeLivraisonRepository.findByOrdreReparationId(ordre.getId()).orElse(null);
            if (bl != null && bl.getFacture() != null) {
                facture = bl.getFacture();
            }
        }
        if (facture != null) {
            dto.setFacture(FactureResponse.from(facture));
            dto.setTypeDocument("FACTURE");
            dto.setHasDocument(true);
            return dto;
        }

        NoteDePrix noteDePrix = noteDePrixRepository.findFirstByOrdreReparationId(ordre.getId()).orElse(null);
        if (noteDePrix == null) {
            BonDeLivraison bl = bonDeLivraisonRepository.findByOrdreReparationId(ordre.getId()).orElse(null);
            if (bl != null && bl.getNoteDePrix() != null) {
                noteDePrix = bl.getNoteDePrix();
            }
        }
        if (noteDePrix != null) {
            dto.setNoteDePrix(NoteDePrixResponse.from(noteDePrix));
            dto.setTypeDocument("NOTE_DE_PRIX");
            dto.setHasDocument(true);
            return dto;
        }

        dto.setHasDocument(false);
        dto.setTypeDocument(null);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepPretALivrerResponseDto getStepPretALivrer(Long id) {
        StepFacturationResponseDto facturation = getStepFacturation(id);
        StepPretALivrerResponseDto dto = new StepPretALivrerResponseDto();
        org.springframework.beans.BeanUtils.copyProperties(facturation, dto);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepLivraisonResponseDto getStepLivraison(Long id) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StepLivraisonResponseDto dto = new StepLivraisonResponseDto();
        dto.setId(ordre.getId());
        dto.setNumero(ordre.getNumero());
        dto.setStatut(ordre.getStatut() != null ? ordre.getStatut().name() : null);
        if (ordre.getVehicule() != null) dto.setVehiculeId(ordre.getVehicule().getId());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public StepReceptionDto updateStepReception(Long id, StepReceptionDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Ordre de réparation non trouvé"));
        verifierTravauxDemandesImmuables(ordre, dto == null ? null : dto.getDescriptionTravaux(), null);
        StepReceptionDto response = new StepReceptionDto();
        response.setDescriptionTravaux(ordre.getDescriptionTravaux());
        return response;
    }

    @Override
    @Transactional
    public StepDiagnosticDto updateStepDiagnostic(Long id, StepDiagnosticDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        verifierEtapeAvantOrdreTravail(ordre);
        updateBaseStepFields(ordre, dto);
        if (dto.getTechnicienId() != null) {
            Technicien technicien = technicienRepository.findById(dto.getTechnicienId()).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Technicien non trouvé"));
            Diagnostic diag = ordre.getDiagnostic();
            if (diag == null) {
                diag = Diagnostic.builder().ordreReparation(ordre).garage(ordre.getGarage()).build();
                ordre.setDiagnostic(diag);
            }
            verifierTechnicienDuGarage(technicien, ordre);
            diag.ajouterTechnicien(technicien);
            if (diag.getStatut() == null || diag.getStatut() == StatutDiagnostic.EN_ATTENTE) {
                diag.setStatut(StatutDiagnostic.EN_COURS);
                if (diag.getDateDebut() == null) diag.setDateDebut(LocalDateTime.now());
            }
        }
        ordreReparationRepository.save(ordre);
        return dto;
    }

    @Override
    @Transactional
    public StepPiecesMoDto updateStepPiecesMo(Long id, StepPiecesMoDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        verifierEtapeAvantOrdreTravail(ordre);
        verifierEtapePiecesMoAccessible(ordre);
        updateBaseStepFields(ordre, dto);
        ordreReparationRepository.save(ordre);

        OrdreReparationRequest req = new OrdreReparationRequest();
        if (dto.getLignesPieces() != null) {
            req.setLignesPieces(dto.getLignesPieces().stream().map(l -> 
                new LigneOrdreReparationPieceRequest(l.getPieceId(), l.getQuantite(), (l.getPrix() != null ? l.getPrix().intValue() : 0), l.getIsCustom(), l.getDesignationPds(), l.getTauxRemise(), l.getId())
            ).collect(Collectors.toList()));
        }
        if (dto.getLignesMainDoeuvres() != null) {
            req.setLignesMainDoeuvres(dto.getLignesMainDoeuvres().stream().map(l -> 
                new LigneOrdreReparationMainDoeuvreRequest(l.getMainDoeuvreId(), l.getNbreHeure(), (l.getPrix() != null ? l.getPrix().intValue() : 0), l.getTauxRemise(), l.getId())
            ).collect(Collectors.toList()));
        }
        boolean proformaExistedBefore = proformaRepository.findByOrdreReparationId(id).isPresent();
        updateOrdreReparation(id, req);

        if (proformaExistedBefore) {
            Proforma proforma = proformaService.getByOrdreReparationId(id);
            if (proforma != null) {
                ProformaUpdateRequest proformaReq = new ProformaUpdateRequest();
                if (dto.getLignesPieces() != null) {
                    proformaReq.setLignesPieces(dto.getLignesPieces().stream().map(l -> {
                        LigneFacturationPieceRequest pReq = new LigneFacturationPieceRequest();
                        pReq.setPieceId(l.getPieceId());
                        pReq.setQuantite(l.getQuantite());
                        pReq.setPrix(l.getPrix() != null ? l.getPrix().intValue() : 0);
                        pReq.setIsCustom(l.getIsCustom());
                        pReq.setDesignationPds(l.getDesignationPds());
                        pReq.setTauxRemise(l.getTauxRemise());
                        return pReq;
                    }).collect(Collectors.toList()));
                }
                if (dto.getLignesMainDoeuvres() != null) {
                    proformaReq.setLignesMainDoeuvres(dto.getLignesMainDoeuvres().stream().map(l -> {
                        LigneFacturationMainDoeuvreRequest mReq = new LigneFacturationMainDoeuvreRequest();
                        mReq.setMainDoeuvreId(l.getMainDoeuvreId());
                        mReq.setNbreHeure(l.getNbreHeure());
                        mReq.setTarifHoraire(l.getPrix() != null ? l.getPrix().intValue() : 0);
                        mReq.setTauxRemise(l.getTauxRemise());
                        return mReq;
                    }).collect(Collectors.toList()));
                }
                proformaService.update(proforma.getId(), proformaReq);
            }
        }

        return dto;
    }

    @Override
    @Transactional
    public StepProformaDto updateStepProforma(Long id, StepProformaDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        StatutOrdreReparation ancienStatut = ordre.getStatut();
        updateBaseStepFields(ordre, dto);
        ordre = ordreReparationRepository.save(ordre);
        if (ordre.getStatut() == StatutOrdreReparation.PROFORMA
                && ancienStatut != StatutOrdreReparation.PROFORMA) {
            envoyerProformaAutomatique(ordre);
        }
        return dto;
    }

    @Override
    @Transactional
    public StepApprovisionnementDto updateStepApprovisionnement(Long id, StepApprovisionnementDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        updateBaseStepFields(ordre, dto);
        ordreReparationRepository.save(ordre);
        return dto;
    }

    @Override
    @Transactional
    public StepBonSortieDto updateStepBonSortie(Long id, StepBonSortieDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        updateBaseStepFields(ordre, dto);
        ordreReparationRepository.save(ordre);
        return dto;
    }

    @Override
    @Transactional
    public StepAssignationDto updateStepAssignation(Long id, StepAssignationDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        updateBaseStepFields(ordre, dto);
        if (dto.getTechniciensIds() != null) {
            ordre.getTechniciensReparation().clear();
            for (Long tId : dto.getTechniciensIds()) {
                Technicien t = technicienRepository.findById(tId).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Technicien non trouvé"));
                ordre.getTechniciensReparation().add(t);
            }
        }
        ordreReparationRepository.save(ordre);
        return dto;
    }

    @Override
    @Transactional
    public StepReparationDto updateStepReparation(Long id, StepReparationDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        updateBaseStepFields(ordre, dto);
        ordreReparationRepository.save(ordre);
        return dto;
    }

    @Override
    @Transactional
    public StepPaiementDto updateStepPaiement(Long id, StepPaiementDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        updateBaseStepFields(ordre, dto);
        ordreReparationRepository.save(ordre);
        return dto;
    }

    @Override
    @Transactional
    public StepFacturationDto updateStepFacturation(Long id, StepFacturationDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        updateBaseStepFields(ordre, dto);
        ordreReparationRepository.save(ordre);
        return dto;
    }

    @Override
    @Transactional
    public StepPretALivrerDto updateStepPretALivrer(Long id, StepPretALivrerDto dto) {
        updateStepFacturation(id, dto);
        return dto;
    }

    @Override
    @Transactional
    public StepLivraisonDto updateStepLivraison(Long id, StepLivraisonDto dto) {
        OrdreReparation ordre = ordreReparationRepository.findById(id).map(GarageAccess::inCurrentGarage).orElseThrow(() -> new RuntimeException("Fiche Atelier non trouvée"));
        updateBaseStepFields(ordre, dto);
        ordreReparationRepository.save(ordre);
        return dto;
    }

    private java.math.BigDecimal tauxRemise(Double taux) {
        double valeur = taux == null ? 0 : taux;
        if (!Double.isFinite(valeur) || valeur < 0 || valeur > 100) {
            throw new IllegalArgumentException("Le taux de remise doit être compris entre 0 et 100 %");
        }
        return java.math.BigDecimal.valueOf(valeur);
    }

    private record PdsRequestKey(String designation, Integer prix, java.math.BigDecimal tauxRemise) {}

    private List<LigneOrdreReparationPieceRequest> consoliderPdsIdentiques(List<LigneOrdreReparationPieceRequest> lignes) {
        List<LigneOrdreReparationPieceRequest> resultat = new ArrayList<>();
        java.util.Map<PdsRequestKey, Integer> indexParCle = new LinkedHashMap<>();
        for (LigneOrdreReparationPieceRequest ligne : lignes) {
            if (!Boolean.TRUE.equals(ligne.isCustom()) || ligne.designationPds() == null || ligne.designationPds().isBlank()) {
                resultat.add(ligne);
                continue;
            }
            if (ligne.quantite() == null || ligne.quantite() <= 0) {
                throw new IllegalArgumentException("La quantité de chaque pièce doit être supérieure à zéro.");
            }
            String designation = ligne.designationPds().trim().replaceAll("\\s+", " ");
            PdsRequestKey cle = new PdsRequestKey(designation.toLowerCase(java.util.Locale.ROOT),
                    prixPds(ligne), java.math.BigDecimal.valueOf(ligne.tauxRemise() == null ? 0 : ligne.tauxRemise()).stripTrailingZeros());
            Integer index = indexParCle.get(cle);
            if (index == null) {
                indexParCle.put(cle, resultat.size());
                resultat.add(new LigneOrdreReparationPieceRequest(ligne.pieceId(), ligne.quantite(), prixPds(ligne),
                        ligne.isCustom(), designation, ligne.tauxRemise(), ligne.id()));
            } else {
                LigneOrdreReparationPieceRequest existante = resultat.get(index);
                resultat.set(index, new LigneOrdreReparationPieceRequest(existante.pieceId(),
                        (existante.quantite() == null ? 0 : existante.quantite()) + (ligne.quantite() == null ? 0 : ligne.quantite()),
                        existante.prix(), existante.isCustom(),
                        existante.designationPds(), existante.tauxRemise(), existante.id()));
            }
        }
        return resultat;
    }

    private Integer prixPds(LigneOrdreReparationPieceRequest ligne) {
        return ligne.prix() == null ? 0 : ligne.prix();
    }
}
