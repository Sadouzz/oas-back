package sn.oas.facturation.features.proforma.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.service.ClientService;
import sn.oas.facturation.features.facture.dto.FactureResponse;
import sn.oas.facturation.features.proforma.dto.ProformaCreateRequest;
import sn.oas.facturation.features.proforma.dto.ProformaDetailsResponseDto;
import sn.oas.facturation.features.proforma.dto.ProformaListResponse;
import sn.oas.facturation.features.proforma.dto.ProformaResponse;
import sn.oas.facturation.features.proforma.dto.ProformaUpdateRequest;
import sn.oas.facturation.features.proforma.dto.ProformaEmailSendRequest;
import sn.oas.facturation.features.proforma.dto.ProformaEmailSendResponse;
import sn.oas.facturation.features.proforma.dto.ProformaEmailDecisionInfoResponse;
import sn.oas.facturation.features.proforma.dto.ProformaEmailDecisionResponse;
import sn.oas.facturation.features.proforma.service.ProformaService;
import sn.oas.facturation.shared.exception.ForbiddenException;
import sn.oas.facturation.shared.exception.BadRequestException;


import java.util.List;

@RestController
@RequestMapping("/api/proformas")
@RequiredArgsConstructor
@Tag(name = "Proforma", description = "API pour la gestion des factures proforma")
public class ProformaController {

    private final ProformaService proformaService;
    private final ClientService clientService;

    @PreAuthorize("@garageAccess.allowed('PROFORMA_CREATE')")
    @PostMapping
    @Operation(summary = "Créer un proforma")
    public ResponseEntity<ProformaResponse> create(@Valid @RequestBody ProformaCreateRequest request) {
        return new ResponseEntity<>(ProformaResponse.from(proformaService.create(request)), HttpStatus.CREATED);
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_UPDATE')")
    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour un proforma")
    public ResponseEntity<ProformaResponse> update(@PathVariable Long id, @Valid @RequestBody ProformaUpdateRequest request) {
        return ResponseEntity.ok(ProformaResponse.from(proformaService.update(id, request)));
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_VALIDATE')")
    @PutMapping("/{id}/valider")
    @Operation(summary = "Valider un proforma (accord client)")
    public ResponseEntity<ProformaResponse> valider(@PathVariable Long id) {
        return ResponseEntity.ok(ProformaResponse.from(proformaService.valider(id)));
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_VALIDATE')")
    @PostMapping("/{id}/valider-envoi")
    @Operation(summary = "Valider les prix par le chef d'atelier et rendre le proforma visible/envoyé au client")
    public ResponseEntity<ProformaResponse> validerEnvoi(@PathVariable Long id) {
        return ResponseEntity.ok(ProformaResponse.from(proformaService.validerEnvoi(id)));
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_SEND')")
    @PostMapping("/{id}/email-decision")
    @Operation(summary = "Envoyer par e-mail un proforma avec les choix d'acceptation et de refus")
    public ResponseEntity<ProformaEmailSendResponse> envoyerParEmailAvecDecision(
            @PathVariable Long id, @Valid @RequestBody ProformaEmailSendRequest request) {
        return ResponseEntity.ok(proformaService.envoyerParEmailAvecDecision(id, request.email()));
    }

    @GetMapping("/email-decision/{token}")
    @Operation(summary = "Afficher les informations minimales d'une décision client par e-mail")
    public ResponseEntity<ProformaEmailDecisionInfoResponse> getEmailDecisionInfo(@PathVariable String token) {
        return ResponseEntity.ok(proformaService.getEmailDecisionInfo(token));
    }

    @PostMapping("/email-decision/{token}")
    @Operation(summary = "Enregistrer le choix du client depuis un lien de décision par e-mail")
    public ResponseEntity<ProformaEmailDecisionResponse> repondreParEmail(@PathVariable String token) {
        return ResponseEntity.ok(proformaService.repondreParEmail(token));
    }

    /*
    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un proforma par son ID")
    public ResponseEntity<ProformaResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ProformaResponse.from(proformaService.getById(id)));
    }
    */

    @PreAuthorize("@garageAccess.allowed('PROFORMA_READ')")
    @GetMapping("/{id}")
    @Operation(summary = "Récupérer les détails complets d'un proforma (lignes pièces et MO détaillées)")
    public ResponseEntity<ProformaDetailsResponseDto> getDetails(@PathVariable Long id) {
        return ResponseEntity.ok(ProformaDetailsResponseDto.from(proformaService.getById(id)));
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_READ')")
    @GetMapping("/ordre-reparation/{ordreReparationId}")
    @Operation(summary = "Récupérer le proforma lié à une fiche atelier")
    public ResponseEntity<ProformaDetailsResponseDto> getByOrdreReparationId(@PathVariable Long ordreReparationId) {
        var p = proformaService.getByOrdreReparationId(ordreReparationId);
        return p != null ? ResponseEntity.ok(ProformaDetailsResponseDto.from(p)) : ResponseEntity.noContent().build();
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_READ')")
    @GetMapping
    @Operation(summary = "Récupérer tous les proformas ou rechercher par mot-clé avec pagination")
    public ResponseEntity<Page<ProformaListResponse>> getAll(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (keyword != null && !keyword.trim().isEmpty()) {
            return ResponseEntity.ok(proformaService.search(keyword.trim(), page, size).map(ProformaListResponse::from));
        }
        return ResponseEntity.ok(proformaService.getAll(page, size).map(ProformaListResponse::from));
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_READ')")
    @GetMapping("/search")
    @Operation(summary = "Rechercher des proformas")
    public ResponseEntity<?> search(
            @RequestParam String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        if (page != null && size != null) {
            return ResponseEntity.ok(proformaService.search(keyword.trim(), page, size).map(ProformaListResponse::from));
        }
        return ResponseEntity.ok(proformaService.search(keyword).stream().map(ProformaListResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_READ')")
    @GetMapping("/recent")
    @Operation(summary = "Récupérer les proformas récents")
    public ResponseEntity<List<ProformaListResponse>> getRecent() {
        return ResponseEntity.ok(proformaService.getRecentProformas().stream().map(ProformaListResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_DELETE')")
    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un proforma")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        proformaService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_READ')")
    @GetMapping("/{id}/pdf")
    @Operation(summary = "Générer le PDF d'un proforma")
    public ResponseEntity<byte[]> generatePdf(@PathVariable Long id, @RequestParam(defaultValue = "AVEC_ENTETE") String layoutKey) {
        var proforma = proformaService.getById(id);
        byte[] pdfBytes = proformaService.generatePdf(id, layoutKey);
        String numero = proforma.getNumero() != null ? proforma.getNumero() : String.valueOf(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "inline; filename=\"Proforma-" + numero + "-" + layoutKey.toLowerCase() + ".pdf\"");
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }

    @PreAuthorize("@garageAccess.allowed('PROFORMA_CONVERT')")
    @PostMapping("/{id}/convert")
    @Operation(summary = "Convertir un proforma en facture finale")
    public ResponseEntity<FactureResponse> convertToFacture(@PathVariable Long id) {
        return ResponseEntity.ok(FactureResponse.from(proformaService.convertToFacture(id)));
    }

    // --- Client endpoints ---
    @GetMapping("/me")
    @Operation(summary = "Lister les proformas du client connecté")
    public ResponseEntity<List<ProformaListResponse>> getMyProformas() {
        Client client = clientService.getClientConnecte();
        return ResponseEntity.ok(proformaService.getClientProformas(client).stream().map(ProformaListResponse::from).toList());
    }

    @GetMapping("/me/{id}")
    @Operation(summary = "Récupérer un proforma visible du client connecté")
    public ResponseEntity<ProformaResponse> getMyProforma(@PathVariable Long id) {
        Client client = clientService.getClientConnecte();
        var proforma = proformaService.getById(id);
        assertClientCanAccess(client, proforma);
        return ResponseEntity.ok(ProformaResponse.from(proforma));
    }

    @GetMapping("/me/{id}/pdf")
    @Operation(summary = "Télécharger le PDF d'un proforma visible du client connecté")
    public ResponseEntity<byte[]> downloadMyProformaPdf(@PathVariable Long id,
            @RequestParam(defaultValue = "AVEC_ENTETE") String layoutKey) {
        Client client = clientService.getClientConnecte();
        var proforma = proformaService.getById(id);
        assertClientCanAccess(client, proforma);
        byte[] pdfBytes = proformaService.generatePdf(id, layoutKey);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Proforma-" + proforma.getNumero() + ".pdf\"")
                .body(pdfBytes);
    }

    private void assertClientCanAccess(Client client, sn.oas.facturation.features.proforma.data.entity.Proforma proforma) {
        var ordre = proforma.getOrdreReparation();
        var owner = ordre == null ? null : ordre.getClient();
        if (owner == null && ordre != null && ordre.getVehicule() != null) owner = ordre.getVehicule().getClient();
        if (owner == null || !owner.getId().equals(client.getId())) {
            throw new ForbiddenException("Accès non autorisé à ce proforma");
        }
        if (!Boolean.TRUE.equals(proforma.getVisibleClient())) {
            throw new BadRequestException("Ce proforma n'est pas encore disponible.");
        }
    }

    @PutMapping("/{id}/client-valider")
    @Operation(summary = "Valider un proforma par le client")
    public ResponseEntity<ProformaResponse> clientValider(@PathVariable Long id) {
        Client client = clientService.getClientConnecte();
        return ResponseEntity.ok(ProformaResponse.from(proformaService.clientValider(client, id)));
    }

    @PutMapping("/{id}/client-refuser")
    @Operation(summary = "Refuser un proforma par le client")
    public ResponseEntity<ProformaResponse> clientRefuser(@PathVariable Long id) {
        Client client = clientService.getClientConnecte();
        return ResponseEntity.ok(ProformaResponse.from(proformaService.clientRefuser(client, id)));
    }
}
