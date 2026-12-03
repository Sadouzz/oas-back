package sn.oas.facturation.features.devisPrevisionnel.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.service.ClientService;
import sn.oas.facturation.features.devisPrevisionnel.data.entity.DevisPrevisionnel;
import sn.oas.facturation.features.devisPrevisionnel.dto.DevisPrevisionnelListResponse;
import sn.oas.facturation.features.devisPrevisionnel.dto.DevisPrevisionnelRequest;
import sn.oas.facturation.features.devisPrevisionnel.dto.DevisPrevisionnelResponseDto;
import sn.oas.facturation.features.devisPrevisionnel.service.DevisPrevisionnelService;
import sn.oas.facturation.shared.exception.ForbiddenException;

import java.util.List;

@Tag(name = "Devis prévisionnels", description = "Gestion des devis prévisionnels")
@RestController
@RequestMapping("/api/devis-previsionnels")
@RequiredArgsConstructor
public class DevisPrevisionnelController {

    private final DevisPrevisionnelService devisPrevisionnelService;
    private final ClientService clientService;

    @Operation(summary = "Créer un devis prévisionnel")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Devis créé avec succès"),
            @ApiResponse(responseCode = "400", description = "Client ou véhicule invalide")
    })
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_CREATE')")
    @PostMapping
    public ResponseEntity<DevisPrevisionnelResponseDto> creer(@RequestBody DevisPrevisionnelRequest request) {
        return new ResponseEntity<>(DevisPrevisionnelResponseDto.from(devisPrevisionnelService.creer(request)), HttpStatus.CREATED);
    }

    @Operation(summary = "Modifier un devis prévisionnel")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Devis modifié avec succès"),
            @ApiResponse(responseCode = "400", description = "Données invalides ou devis introuvable")
    })
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_UPDATE')")
    @PutMapping("/{id}")
    public ResponseEntity<DevisPrevisionnelResponseDto> modifier(@PathVariable Long id,
            @RequestBody DevisPrevisionnelRequest request) {
        return ResponseEntity.ok(DevisPrevisionnelResponseDto.from(devisPrevisionnelService.modifier(id, request)));
    }

    @Operation(summary = "Supprimer un devis prévisionnel")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Devis supprimé avec succès"),
            @ApiResponse(responseCode = "404", description = "Devis introuvable")
    })
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_DELETE')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        devisPrevisionnelService.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Obtenir un devis par son ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Devis trouvé"),
            @ApiResponse(responseCode = "404", description = "Devis introuvable")
    })
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_READ')")
    @GetMapping("/{id}")
    public ResponseEntity<DevisPrevisionnelResponseDto> getById(@PathVariable Long id) {
        return ResponseEntity.ok(DevisPrevisionnelResponseDto.from(devisPrevisionnelService.getById(id)));
    }

    @Operation(summary = "Récupérer les détails d'un devis prévisionnel")
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_READ')")
    @GetMapping("/{id}/details")
    public ResponseEntity<DevisPrevisionnelResponseDto> getDetails(@PathVariable Long id) {
        return ResponseEntity.ok(DevisPrevisionnelResponseDto.from(devisPrevisionnelService.getById(id)));
    }

    @Operation(summary = "Obtenir le dernier devis par l'ID de la fiche atelier")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Devis trouvé"),
            @ApiResponse(responseCode = "204", description = "Aucun devis lié à cette fiche atelier")
    })
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_READ')")
    @GetMapping("/fiche-atelier/{ficheAtelierId}")
    public ResponseEntity<DevisPrevisionnelResponseDto> getByFicheAtelierId(@PathVariable Long ficheAtelierId) {
        return devisPrevisionnelService.getByFicheAtelierId(ficheAtelierId)
                .map(DevisPrevisionnelResponseDto::from)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    @Operation(summary = "Lister tous les devis d'une fiche atelier")
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_READ')")
    @GetMapping("/fiche-atelier/{ficheAtelierId}/list")
    public ResponseEntity<List<DevisPrevisionnelListResponse>> getListByFicheAtelierId(@PathVariable Long ficheAtelierId) {
        return ResponseEntity.ok(devisPrevisionnelService.getListByFicheAtelierId(ficheAtelierId)
                .stream().map(DevisPrevisionnelListResponse::from).toList());
    }

    @Operation(summary = "Lister tous les devis d'un ordre de réparation")
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_READ')")
    @GetMapping("/ordre-reparation/{ordreReparationId}")
    public ResponseEntity<List<DevisPrevisionnelListResponse>> getByOrdreReparationId(@PathVariable Long ordreReparationId) {
        return ResponseEntity.ok(devisPrevisionnelService.getByOrdreReparationId(ordreReparationId)
                .stream().map(DevisPrevisionnelListResponse::from).toList());
    }

    @Operation(summary = "Lister les devis prévisionnels", description = "Retourne tous les devis. Filtrable par clientId, vehiculeId ou keyword, avec pagination.")
    @ApiResponse(responseCode = "200", description = "Liste retournée")
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_READ')")
    @GetMapping
    public ResponseEntity<?> getAll(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) Long vehiculeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        if (keyword != null && !keyword.trim().isEmpty())
            return ResponseEntity.ok(devisPrevisionnelService.search(keyword.trim(), page, size).map(DevisPrevisionnelListResponse::from));
        if (clientId != null)
            return ResponseEntity.ok(devisPrevisionnelService.getByClient(clientId).stream().map(DevisPrevisionnelListResponse::from).toList());
        if (vehiculeId != null)
            return ResponseEntity.ok(devisPrevisionnelService.getByVehicule(vehiculeId).stream().map(DevisPrevisionnelListResponse::from).toList());
        return ResponseEntity.ok(devisPrevisionnelService.getAll(page, size).map(DevisPrevisionnelListResponse::from));
    }

    @Operation(summary = "Rechercher des devis prévisionnels")
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_READ')")
    @GetMapping("/search")
    public ResponseEntity<List<DevisPrevisionnelListResponse>> search(@RequestParam String keyword) {
        return ResponseEntity.ok(devisPrevisionnelService.search(keyword).stream().map(DevisPrevisionnelListResponse::from).toList());
    }

    @Operation(summary = "Générer le PDF d'un devis prévisionnel")
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_READ')")
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> generatePdf(@PathVariable Long id, @RequestParam(defaultValue = "AVEC_ENTETE") String layoutKey) {
        DevisPrevisionnel devis = devisPrevisionnelService.getById(id);
        byte[] pdfBytes = devisPrevisionnelService.generatePdf(id, layoutKey);
        String numero = devis.getNumero() != null ? devis.getNumero() : String.valueOf(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "inline; filename=\"Devis-" + numero + "-" + layoutKey.toLowerCase() + ".pdf\"");
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }

    @Operation(summary = "Valider un devis prévisionnel")
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_VALIDATE')")
    @PutMapping("/{id}/valider")
    public ResponseEntity<DevisPrevisionnelResponseDto> valider(@PathVariable Long id) {
        return ResponseEntity.ok(DevisPrevisionnelResponseDto.from(devisPrevisionnelService.valider(id)));
    }

    @Operation(summary = "Annuler un devis prévisionnel")
    @PreAuthorize("@garageAccess.allowed('ESTIMATE_CANCEL')")
    @PutMapping("/{id}/annuler")
    public ResponseEntity<DevisPrevisionnelResponseDto> annuler(@PathVariable Long id) {
        return ResponseEntity.ok(DevisPrevisionnelResponseDto.from(devisPrevisionnelService.annuler(id)));
    }

    // --- Client endpoints ---
    @Operation(summary = "Lister les devis prévisionnels du client connecté")
    @GetMapping("/me")
    public ResponseEntity<List<DevisPrevisionnelListResponse>> getMyDevis() {
        Client client = clientService.getClientConnecte();
        return ResponseEntity.ok(devisPrevisionnelService.getClientDevis(client).stream().map(DevisPrevisionnelListResponse::from).toList());
    }

    @GetMapping("/me/{id}")
    @Operation(summary = "Récupérer un devis prévisionnel du client connecté")
    public ResponseEntity<DevisPrevisionnel> getMyDevisById(@PathVariable Long id) {
        Client client = clientService.getClientConnecte();
        DevisPrevisionnel devis = devisPrevisionnelService.getById(id);
        assertClientOwns(client, devis);
        return ResponseEntity.ok(devis);
    }

    @GetMapping("/me/{id}/pdf")
    @Operation(summary = "Télécharger le PDF d'un devis prévisionnel du client connecté")
    public ResponseEntity<byte[]> downloadMyDevisPdf(@PathVariable Long id,
            @RequestParam(defaultValue = "AVEC_ENTETE") String layoutKey) {
        Client client = clientService.getClientConnecte();
        DevisPrevisionnel devis = devisPrevisionnelService.getById(id);
        assertClientOwns(client, devis);
        byte[] pdfBytes = devisPrevisionnelService.generatePdf(id, layoutKey);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"Devis-" + (devis.getNumero() != null ? devis.getNumero() : id) + ".pdf\"");
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }

    private void assertClientOwns(Client client, DevisPrevisionnel devis) {
        if (devis.getClient() == null || !devis.getClient().getId().equals(client.getId())) {
            throw new ForbiddenException("Accès non autorisé à ce devis");
        }
    }

    @Operation(summary = "Accepter un devis prévisionnel par le client")
    @PutMapping("/{id}/client-accepter")
    public ResponseEntity<DevisPrevisionnelResponseDto> clientAccepter(@PathVariable Long id) {
        Client client = clientService.getClientConnecte();
        return ResponseEntity.ok(DevisPrevisionnelResponseDto.from(devisPrevisionnelService.clientAccepter(client, id)));
    }

    @Operation(summary = "Refuser un devis prévisionnel par le client")
    @PutMapping("/{id}/client-refuser")
    public ResponseEntity<DevisPrevisionnelResponseDto> clientRefuser(@PathVariable Long id) {
        Client client = clientService.getClientConnecte();
        return ResponseEntity.ok(DevisPrevisionnelResponseDto.from(devisPrevisionnelService.clientRefuser(client, id)));
    }
}
