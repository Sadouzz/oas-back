package sn.oas.facturation.features.avoirHT.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import sn.oas.facturation.features.avoirHT.dto.request.AvoirHTCreateRequest;
import sn.oas.facturation.features.avoirHT.dto.response.AvoirHTResponse;
import sn.oas.facturation.features.avoirHT.service.AvoirHTService;

import java.util.List;

@RestController
@RequestMapping("/api/avoirs-ht")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('AGENT', 'SUPER_AGENT', 'MASTER', 'CHEF_ATELIER', 'AGENT_MAGASIN')")
@Tag(name = "Avoirs HT", description = "API pour la gestion des avoirs Hors Taxe")
public class AvoirHTController {

    private final AvoirHTService avoirHTService;

    @PreAuthorize("@garageAccess.allowed('CREDIT_HT_CREATE')")
    @PostMapping
    @Operation(summary = "Créer un avoir HT")
    public ResponseEntity<AvoirHTResponse> create(@RequestBody AvoirHTCreateRequest request) {
        return new ResponseEntity<>(AvoirHTResponse.from(avoirHTService.create(request)), HttpStatus.CREATED);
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
