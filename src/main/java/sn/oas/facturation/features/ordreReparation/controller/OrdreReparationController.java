package sn.oas.facturation.features.ordreReparation.controller;

import sn.oas.facturation.shared.exception.ApiErrorMessages;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.*;

import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.service.ClientService;
import sn.oas.facturation.features.ordreReparation.data.entity.OrdreReparation;
import sn.oas.facturation.features.diagnostic.data.enums.TypePieceJointe;
import sn.oas.facturation.features.diagnostic.dto.PieceJointeDiagnosticRequest;
import sn.oas.facturation.features.diagnostic.dto.PieceJointeDiagnosticResponse;
import sn.oas.facturation.features.diagnostic.dto.RemarqueDiagnosticResponse;
import sn.oas.facturation.features.ordreReparation.dto.OrdreReparationRequest;
import sn.oas.facturation.features.ordreReparation.dto.RestitutionRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import sn.oas.facturation.features.ordreReparation.dto.OrdreReparationListDTO;
import sn.oas.facturation.features.ordreReparation.dto.OrdreReparationResponseDTO;
import sn.oas.facturation.features.ordreReparation.repository.OrdreReparationRepository;
import sn.oas.facturation.features.ordreReparation.service.OrdreReparationService;

import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/ordres-reparation")
@RequiredArgsConstructor
@Tag(name = "Fiches Atelier", description = "API pour la gestion des fiches atelier")
public class OrdreReparationController {

    private final OrdreReparationService ordreReparationService;
    private final ClientService clientService;
    private final OrdreReparationRepository ordreReparationRepository;

    @GetMapping
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Lister toutes les  atelier avec pagination")
    public ResponseEntity<Page<OrdreReparationListDTO>> getAllOrdresReparation(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String search) {
        String term = keyword != null && !keyword.isBlank() ? keyword : search;
        return ResponseEntity
                .ok(ordreReparationService.getAllOrdresReparation(page, size, term).map(OrdreReparationListDTO::from));
    }

    @GetMapping({"/usage", "/rubriques-usage", "/ordres-usage"})
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Vérifier l'utilisation des rubriques dans les ordres de réparation")
    public ResponseEntity<Map<String, Object>> getUsage() {
        return ResponseEntity.ok(Map.of(
                "totalOrdres", ordreReparationRepository.count(),
                "used", java.util.Collections.emptyList()
        ));
    }

    @GetMapping("/me")
    @Operation(summary = "Lister l'historique des interventions/réparations du client connecté")
    public ResponseEntity<List<OrdreReparationListDTO>> getMyInterventions() {
        Client client = clientService.getClientConnecte();
        return ResponseEntity
                .ok(ordreReparationRepository.findClientHistory(client.getId())
                        .stream().map(OrdreReparationListDTO::from).toList());
    }

    @GetMapping("/client/{clientId}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Lister l'historique des réparations d'un client")
    public ResponseEntity<List<OrdreReparationListDTO>> getInterventionsByClient(@PathVariable Long clientId) {
        return ResponseEntity.ok(ordreReparationRepository.findClientHistory(clientId)
                .stream().map(OrdreReparationListDTO::from).toList());
    }

    @GetMapping("/client/{clientId}/historique")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Consulter l'historique paginé des réparations d'un client")
    public ResponseEntity<Page<OrdreReparationListDTO>> getInterventionsByClientPage(
            @PathVariable Long clientId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size) {
        int pageIndex = Math.max(0, page);
        int pageSize = Math.max(1, Math.min(size, 50));
        return ResponseEntity.ok(ordreReparationRepository.findClientHistoryPage(clientId, PageRequest.of(pageIndex, pageSize))
                .map(OrdreReparationListDTO::from));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Récupérer une fiche atelier par son ID")
    public ResponseEntity<?> getOrdreReparationById(@PathVariable Long id) {
        try {
            OrdreReparationResponseDTO dto = ordreReparationService.getOrdreReparationResponseById(id);
            return ResponseEntity.ok(dto);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/summary")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Récupérer le résumé minimal d'une fiche atelier (pour le header)")
    public ResponseEntity<?> getOrdreReparationSummary(@PathVariable Long id) {
        try {
            sn.oas.facturation.features.ordreReparation.dto.responses.OrdreReparationSummaryDto summary = ordreReparationService.getOrdreReparationSummary(id);
            return ResponseEntity.ok(sn.oas.facturation.shared.dto.ApiResponse.success("Opération effectuée avec succès", summary));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PostMapping({"", "/create"})
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_CREATE')")
    @Operation(summary = "Créer une nouvelle fiche atelier")
    public ResponseEntity<?> createOrdreReparation(@RequestBody OrdreReparationRequest request) {
        try {
            OrdreReparation ordreReparation = ordreReparationService.createOrdreReparation(request);
            return ResponseEntity.ok(ordreReparationService.getOrdreReparationResponseById(ordreReparation.getId()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour une fiche atelier")
    public ResponseEntity<?> updateOrdreReparation(@PathVariable Long id, @RequestBody OrdreReparationRequest request) {
        try {
            OrdreReparation ordreReparation = ordreReparationService.updateOrdreReparation(id, request);
            return ResponseEntity.ok(ordreReparationService.getOrdreReparationResponseById(ordreReparation.getId()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-reception")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Réception")
    public ResponseEntity<?> getStepReception(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepReception(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-diagnostic")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Diagnostic")
    public ResponseEntity<?> getStepDiagnostic(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepDiagnostic(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-pieces-mo")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Pièces et Main d'Oeuvre")
    public ResponseEntity<?> getStepPiecesMo(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepPiecesMo(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-assignation")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Assignation")
    public ResponseEntity<?> getStepAssignation(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepAssignation(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-proforma")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Proforma")
    public ResponseEntity<?> getStepProforma(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepProforma(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-ordre-travail")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Ordre de Travail (Step 5)")
    public ResponseEntity<?> getStepOrdreTravail(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepOrdreTravail(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-approvisionnement")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Approvisionnement")
    public ResponseEntity<?> getStepApprovisionnement(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepApprovisionnement(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-bon-sortie")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Bon de Sortie")
    public ResponseEntity<?> getStepBonSortie(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepBonSortie(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-bl")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Bon de Livraison (BL)")
    public ResponseEntity<?> getStepBL(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepBL(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-paiement")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Paiement (alias rétrocompatible)")
    public ResponseEntity<?> getStepPaiement(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepBL(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-facturation")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Facturation (Step 7)")
    public ResponseEntity<?> getStepFacturation(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepFacturation(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-pret-a-livrer")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Prêt à Livrer (alias rétrocompatible)")
    public ResponseEntity<?> getStepPretALivrer(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepFacturation(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-reparation")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Réparation")
    public ResponseEntity<?> getStepReparation(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepReparation(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/{id}/step-livraison")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Obtenir l'étape Livraison")
    public ResponseEntity<?> getStepLivraison(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getStepLivraison(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-reception")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Vérifier la valeur des travaux demandés en lecture seule")
    public ResponseEntity<?> updateStepReception(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepReceptionDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepReception(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-diagnostic")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Diagnostic")
    public ResponseEntity<?> updateStepDiagnostic(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepDiagnosticDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepDiagnostic(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-pieces-mo")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Pièces et Main d'Oeuvre")
    public ResponseEntity<?> updateStepPiecesMo(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepPiecesMoDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepPiecesMo(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-assignation")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Assignation")
    public ResponseEntity<?> updateStepAssignation(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepAssignationDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepAssignation(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-proforma")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Proforma")
    public ResponseEntity<?> updateStepProforma(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepProformaDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepProforma(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-approvisionnement")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Approvisionnement")
    public ResponseEntity<?> updateStepApprovisionnement(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepApprovisionnementDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepApprovisionnement(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-bon-sortie")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Bon de Sortie")
    public ResponseEntity<?> updateStepBonSortie(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepBonSortieDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepBonSortie(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-paiement")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Paiement")
    public ResponseEntity<?> updateStepPaiement(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepPaiementDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepPaiement(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-facturation")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Facturation (Step 7)")
    public ResponseEntity<?> updateStepFacturation(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepFacturationDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepFacturation(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-pret-a-livrer")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Prêt à Livrer (alias rétrocompatible)")
    public ResponseEntity<?> updateStepPretALivrer(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepPretALivrerDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepFacturation(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-reparation")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Réparation")
    public ResponseEntity<?> updateStepReparation(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepReparationDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepReparation(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}/step-livraison")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_UPDATE')")
    @Operation(summary = "Mettre à jour l'étape Livraison")
    public ResponseEntity<?> updateStepLivraison(@PathVariable Long id, @RequestBody sn.oas.facturation.features.ordreReparation.dto.steps.StepLivraisonDto request) {
        try {
            return ResponseEntity.ok(ordreReparationService.updateStepLivraison(id, request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_DELETE')")
    @Operation(summary = "Supprimer une fiche atelier")
    public ResponseEntity<?> deleteOrdreReparation(@PathVariable Long id) {
        try {
            ordreReparationService.deleteOrdreReparation(id);
            return ResponseEntity.ok("{\"message\": \"Fiche Atelier supprimée avec succès !\"}");
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PostMapping("/{ficheId}/techniciens/{technicienId}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_ASSIGN')")
    @Operation(summary = "Assigner un technicien à une fiche atelier")
    public ResponseEntity<?> assignTechnicien(@PathVariable Long ficheId, @PathVariable Long technicienId) {
        try {
            ordreReparationService.assignTechnicien(ficheId, technicienId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @DeleteMapping("/{ficheId}/techniciens/{technicienId}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_ASSIGN')")
    @Operation(summary = "Retirer un technicien d'une fiche atelier")
    public ResponseEntity<?> removeTechnicien(@PathVariable Long ficheId, @PathVariable Long technicienId) {
        try {
            ordreReparationService.removeTechnicien(ficheId, technicienId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PostMapping("/{ficheId}/techniciens-reparation/{technicienId}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_ASSIGN')")
    @Operation(summary = "Assigner un technicien pour la réparation")
    public ResponseEntity<?> assignTechnicienReparation(@PathVariable Long ficheId, @PathVariable Long technicienId) {
        try {
            ordreReparationService.assignTechnicienReparation(ficheId, technicienId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @DeleteMapping("/{ficheId}/techniciens-reparation/{technicienId}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_ASSIGN')")
    @Operation(summary = "Retirer un technicien de la réparation")
    public ResponseEntity<?> removeTechnicienReparation(@PathVariable Long ficheId, @PathVariable Long technicienId) {
        try {
            ordreReparationService.removeTechnicienReparation(ficheId, technicienId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PatchMapping("/{id}/statut")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_STATUS')")
    @Operation(summary = "Mettre à jour le statut d'une fiche atelier")
    public ResponseEntity<?> updateStatut(@PathVariable Long id, @RequestParam String statut) {
        try {
            OrdreReparation fiche = ordreReparationService.updateStatut(id, statut);
            return ResponseEntity.ok(Map.of(
                    "message", "Statut mis à jour avec succès",
                    "id", fiche.getId(),
                    "statut", fiche.getStatut() != null ? fiche.getStatut().name() : statut
            ));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PostMapping("/{id}/restitution")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_HANDOVER')")
    @Operation(summary = "Enregistrer la signature, la garantie et la restitution du véhicule")
    public ResponseEntity<?> restituerVehicule(@PathVariable Long id, @Valid @RequestBody RestitutionRequest request) {
        try {
            ordreReparationService.restituerVehicule(id, request.signature(), request.garantieMois());
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    // ─── Pièces jointes de diagnostic ──────────────────────────────────

    @GetMapping("/{id}/diagnostic/pieces-jointes")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Lister (et filtrer par type) les pièces jointes de diagnostic d'un ordre de réparation")
    public ResponseEntity<?> getPiecesJointesDiagnostic(@PathVariable Long id,
            @RequestParam(required = false) TypePieceJointe type) {
        try {
            List<PieceJointeDiagnosticResponse> pieces = ordreReparationService.getPiecesJointesDiagnostic(id, type);
            return ResponseEntity.ok(pieces);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PostMapping("/{id}/diagnostic/pieces-jointes")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_ATTACH')")
    @Operation(summary = "Ajouter une pièce jointe de diagnostic (photo ou PDF)")
    public ResponseEntity<?> addPieceJointeDiagnostic(@PathVariable Long id,
            @RequestBody PieceJointeDiagnosticRequest request) {
        try {
            PieceJointeDiagnosticResponse piece = ordreReparationService.addPieceJointeDiagnostic(id, request);
            return ResponseEntity.ok(piece);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @DeleteMapping("/{id}/diagnostic/pieces-jointes/{pieceJointeId}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_ATTACH')")
    @Operation(summary = "Supprimer une pièce jointe de diagnostic")
    public ResponseEntity<?> deletePieceJointeDiagnostic(@PathVariable Long id, @PathVariable Long pieceJointeId) {
        try {
            ordreReparationService.deletePieceJointeDiagnostic(id, pieceJointeId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    // ─── Lien Fiche Atelier → Ordre de réparation ──────────────────────

    @PostMapping("/depuis-fiche-atelier/{ficheAtelierId}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_CREATE')")
    @Operation(summary = "Créer un ordre de réparation à partir d'une fiche atelier existante")
    public ResponseEntity<?> createFromFicheAtelier(@PathVariable Long ficheAtelierId) {
        try {
            OrdreReparation ordreReparation = ordreReparationService.createFromFicheAtelier(ficheAtelierId);
            return ResponseEntity.ok(ordreReparationService.getOrdreReparationResponseById(ordreReparation.getId()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @GetMapping("/exists-for-fiche-atelier/{ficheAtelierId}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Vérifier si un ordre de réparation existe déjà pour une fiche atelier")
    public ResponseEntity<?> existsForFicheAtelier(@PathVariable Long ficheAtelierId) {
        return ResponseEntity.ok(Map.of("exists", ordreReparationService.existsByFicheAtelierId(ficheAtelierId)));
    }

    // ─── Remarques de diagnostic ────────────────────────────────────────

    @GetMapping("/{id}/diagnostic/remarques")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_READ')")
    @Operation(summary = "Lister les remarques de diagnostic d'un ordre")
    public ResponseEntity<?> getRemarquesDiagnostic(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ordreReparationService.getRemarquesDiagnostic(id));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PostMapping("/{id}/diagnostic/remarques")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_REMARK')")
    @Operation(summary = "Ajouter une remarque de diagnostic (depuis le portail chef atelier)")
    public ResponseEntity<?> addRemarqueDiagnostic(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        try {
            String contenu = null;
            if (body != null) {
                if (body.get("contenu") != null) {
                    contenu = String.valueOf(body.get("contenu"));
                } else if (body.get("remarque") != null) {
                    contenu = String.valueOf(body.get("remarque"));
                } else if (body.get("message") != null) {
                    contenu = String.valueOf(body.get("message"));
                }
            }
            RemarqueDiagnosticResponse r = ordreReparationService.addRemarqueDiagnostic(id, null, contenu);
            return ResponseEntity.ok(r);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @DeleteMapping("/{id}/diagnostic/remarques/{remarqueId}")
    @PreAuthorize("@garageAccess.allowed('REPAIR_ORDER_REMARK')")
    @Operation(summary = "Supprimer une remarque de diagnostic")
    public ResponseEntity<?> deleteRemarqueDiagnostic(@PathVariable Long id, @PathVariable Long remarqueId) {
        try {
            ordreReparationService.deleteRemarqueDiagnostic(id, remarqueId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }
}
