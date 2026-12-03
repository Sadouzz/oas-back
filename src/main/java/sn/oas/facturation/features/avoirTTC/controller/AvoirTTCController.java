package sn.oas.facturation.features.avoirTTC.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import sn.oas.facturation.features.avoirTTC.dto.AvoirTTCCreateRequest;
import sn.oas.facturation.features.avoirTTC.dto.AvoirTTCResponse;
import sn.oas.facturation.features.avoirTTC.service.AvoirTTCService;
import sn.oas.facturation.features.facturation.dto.AvoirUpdateRequest;
import sn.oas.facturation.features.facturation.dto.DocumentRetournableResponseDto;

import java.util.List;

@RestController
@RequestMapping("/api/avoirs-ttc")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('AGENT', 'SUPER_AGENT', 'MASTER', 'CHEF_ATELIER', 'AGENT_MAGASIN')")
@Tag(name = "Avoirs TTC", description = "API pour la gestion des avoirs TTC rattachés aux factures")
public class AvoirTTCController {

    private final AvoirTTCService avoirTTCService;

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_CREATE')")
    @PostMapping
    @Operation(summary = "Créer un avoir TTC rattaché à une facture")
    public ResponseEntity<AvoirTTCResponse> create(@Valid @RequestBody AvoirTTCCreateRequest request) {
        return new ResponseEntity<>(AvoirTTCResponse.from(avoirTTCService.create(request)), HttpStatus.CREATED);
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_UPDATE')")
    @PutMapping("/{id}")
    @Operation(summary = "Modifier un avoir TTC (ajout / retrait / modification de pièces et main-d'œuvre)")
    public ResponseEntity<AvoirTTCResponse> update(@PathVariable Long id, @Valid @RequestBody AvoirUpdateRequest request) {
        return ResponseEntity.ok(AvoirTTCResponse.from(avoirTTCService.update(id, request)));
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_READ')")
    @GetMapping("/facture/{factureId}")
    @Operation(summary = "Lister les avoirs TTC rattachés à une facture")
    public ResponseEntity<List<AvoirTTCResponse>> getByFacture(@PathVariable Long factureId) {
        return ResponseEntity.ok(avoirTTCService.getByFactureId(factureId).stream()
                .map(AvoirTTCResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_READ')")
    @GetMapping("/facture/{factureId}/retournables")
    @Operation(summary = "Récupérer les lignes et quantités restantes retournables d'une facture")
    public ResponseEntity<DocumentRetournableResponseDto> getLignesRetournables(
            @PathVariable Long factureId,
            @RequestParam(required = false) Long exclureAvoirId) {
        return ResponseEntity.ok(avoirTTCService.getLignesRetournables(factureId, exclureAvoirId));
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_READ')")
    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un avoir TTC par son ID")
    public ResponseEntity<AvoirTTCResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(AvoirTTCResponse.from(avoirTTCService.getById(id)));
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_READ')")
    @GetMapping
    @Operation(summary = "Récupérer tous les avoirs TTC ou rechercher par mot-clé")
    public ResponseEntity<?> getAll(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (keyword != null && !keyword.trim().isEmpty()) {
            return ResponseEntity.ok(avoirTTCService.search(keyword.trim(), page, size).map(AvoirTTCResponse::from));
        }
        return ResponseEntity.ok(avoirTTCService.getAll(page, size).map(AvoirTTCResponse::from));
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_READ')")
    @GetMapping("/search")
    @Operation(summary = "Rechercher des avoirs TTC")
    public ResponseEntity<?> search(
            @RequestParam String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        if (page != null && size != null) {
            return ResponseEntity.ok(avoirTTCService.search(keyword.trim(), page, size).map(AvoirTTCResponse::from));
        }
        return ResponseEntity.ok(avoirTTCService.search(keyword).stream().map(AvoirTTCResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_READ')")
    @GetMapping("/recent")
    @Operation(summary = "Récupérer les avoirs TTC récents")
    public ResponseEntity<List<AvoirTTCResponse>> getRecent() {
        return ResponseEntity.ok(avoirTTCService.getRecentAvoirs().stream().map(AvoirTTCResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_DELETE')")
    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un avoir TTC")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        avoirTTCService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_TTC_READ')")
    @GetMapping("/{id}/pdf")
    @Operation(summary = "Générer le PDF d'un avoir TTC")
    public ResponseEntity<byte[]> generatePdf(@PathVariable Long id, @RequestParam(defaultValue = "AVEC_ENTETE") String layoutKey) {
        try {
            byte[] pdfBytes = avoirTTCService.generatePdf(id, layoutKey);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDispositionFormData("attachment", "AvoirTTC_" + id + "_" + layoutKey.toLowerCase() + ".pdf");
            return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
        } catch (UnsupportedOperationException e) {
            return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
        }
    }
}
