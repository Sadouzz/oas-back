package sn.oas.facturation.features.avoirHT.controller;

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
import sn.oas.facturation.features.avoirHT.dto.request.AvoirHTCreateRequest;
import sn.oas.facturation.features.avoirHT.dto.response.AvoirHTResponse;
import sn.oas.facturation.features.avoirHT.service.AvoirHTService;
import sn.oas.facturation.features.facturation.dto.AvoirUpdateRequest;
import sn.oas.facturation.features.facturation.dto.DocumentRetournableResponseDto;

import java.util.List;

@RestController
@RequestMapping("/api/avoirs-ht")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('AGENT', 'SUPER_AGENT', 'MASTER', 'CHEF_ATELIER', 'AGENT_MAGASIN')")
@Tag(name = "Avoirs HT", description = "API pour la gestion des avoirs HT rattachés aux notes de prix")
public class AvoirHTController {

    private final AvoirHTService avoirHTService;

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_CREATE')")
    @PostMapping
    @Operation(summary = "Créer un avoir HT rattaché à une note de prix")
    public ResponseEntity<AvoirHTResponse> create(@Valid @RequestBody AvoirHTCreateRequest request) {
        return new ResponseEntity<>(AvoirHTResponse.from(avoirHTService.create(request)), HttpStatus.CREATED);
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_UPDATE')")
    @PutMapping("/{id}")
    @Operation(summary = "Modifier un avoir HT (ajout / retrait / modification de pièces et main-d'œuvre)")
    public ResponseEntity<AvoirHTResponse> update(@PathVariable Long id, @Valid @RequestBody AvoirUpdateRequest request) {
        return ResponseEntity.ok(AvoirHTResponse.from(avoirHTService.update(id, request)));
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_READ')")
    @GetMapping("/note-de-prix/{noteDePrixId}")
    @Operation(summary = "Lister les avoirs HT rattachés à une note de prix")
    public ResponseEntity<List<AvoirHTResponse>> getByNoteDePrix(@PathVariable Long noteDePrixId) {
        return ResponseEntity.ok(avoirHTService.getByNoteDePrixId(noteDePrixId).stream()
                .map(AvoirHTResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_READ')")
    @GetMapping("/note-de-prix/{noteDePrixId}/retournables")
    @Operation(summary = "Récupérer les lignes et quantités restantes retournables d'une note de prix")
    public ResponseEntity<DocumentRetournableResponseDto> getLignesRetournables(
            @PathVariable Long noteDePrixId,
            @RequestParam(required = false) Long exclureAvoirId) {
        return ResponseEntity.ok(avoirHTService.getLignesRetournables(noteDePrixId, exclureAvoirId));
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_READ')")
    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un avoir HT par son ID")
    public ResponseEntity<AvoirHTResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(AvoirHTResponse.from(avoirHTService.getById(id)));
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_READ')")
    @GetMapping
    @Operation(summary = "Lister tous les avoirs HT ou rechercher par mot-clé avec pagination")
    public ResponseEntity<Page<AvoirHTResponse>> getAll(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (keyword != null && !keyword.trim().isEmpty()) {
            return ResponseEntity.ok(avoirHTService.search(keyword.trim(), page, size).map(AvoirHTResponse::from));
        }
        return ResponseEntity.ok(avoirHTService.getAll(page, size).map(AvoirHTResponse::from));
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_READ')")
    @GetMapping("/search")
    @Operation(summary = "Rechercher des avoirs HT")
    public ResponseEntity<?> search(
            @RequestParam String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        if (page != null && size != null) {
            return ResponseEntity.ok(avoirHTService.search(keyword.trim(), page, size).map(AvoirHTResponse::from));
        }
        return ResponseEntity.ok(avoirHTService.search(keyword).stream().map(AvoirHTResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_READ')")
    @GetMapping("/recent")
    @Operation(summary = "Récupérer les avoirs HT récents")
    public ResponseEntity<List<AvoirHTResponse>> getRecent() {
        return ResponseEntity.ok(avoirHTService.getRecentAvoirs().stream().map(AvoirHTResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_DELETE')")
    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un avoir HT")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        avoirHTService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_READ')")
    @GetMapping("/{id}/pdf")
    @Operation(summary = "Générer le PDF d'un avoir HT")
    public ResponseEntity<byte[]> generatePdf(@PathVariable Long id, @RequestParam(defaultValue = "AVEC_ENTETE") String layoutKey) {
        try {
            byte[] pdfBytes = avoirHTService.generatePdf(id, layoutKey);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDispositionFormData("attachment", "AvoirHT_" + id + "_" + layoutKey.toLowerCase() + ".pdf");
            return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
        } catch (UnsupportedOperationException e) {
            return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
        }
    }
}
