package sn.oas.facturation.features.bonDeReception.controller;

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
import sn.oas.facturation.features.bonDeReception.dto.BonDeReceptionCreateRequest;
import sn.oas.facturation.features.bonDeReception.dto.BonDeReceptionListResponse;
import sn.oas.facturation.features.bonDeReception.dto.BonDeReceptionResponse;
import sn.oas.facturation.features.bonDeReception.dto.BonDeReceptionUpdateRequest;
import sn.oas.facturation.features.bonDeReception.service.BonDeReceptionService;

import java.util.List;

@RestController
@RequestMapping("/api/bons-de-reception")
@RequiredArgsConstructor
@Tag(name = "Bon de Réception", description = "API pour la gestion des bons de réception")
public class BonDeReceptionController {

    private final BonDeReceptionService bonDeReceptionService;

    @PreAuthorize("@garageAccess.allowed('GOODS_RECEIPT_CREATE')")
    @PostMapping
    @Operation(summary = "Créer un bon de réception")
    public ResponseEntity<BonDeReceptionResponse> create(@Valid @RequestBody BonDeReceptionCreateRequest request) {
        return new ResponseEntity<>(BonDeReceptionResponse.from(bonDeReceptionService.create(request)), HttpStatus.CREATED);
    }

    @PreAuthorize("@garageAccess.allowed('GOODS_RECEIPT_UPDATE')")
    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour un bon de réception")
    public ResponseEntity<BonDeReceptionResponse> update(@PathVariable Long id,
            @Valid @RequestBody BonDeReceptionUpdateRequest request) {
        return ResponseEntity.ok(BonDeReceptionResponse.from(bonDeReceptionService.update(id, request)));
    }

    @PreAuthorize("@garageAccess.allowed('GOODS_RECEIPT_READ')")
    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un bon de réception par son ID")
    public ResponseEntity<BonDeReceptionResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(BonDeReceptionResponse.from(bonDeReceptionService.getById(id)));
    }

    @PreAuthorize("@garageAccess.allowed('GOODS_RECEIPT_READ')")
    @GetMapping
    @Operation(summary = "Lister tous les bons de réception ou rechercher par mot-clé avec pagination")
    public ResponseEntity<Page<BonDeReceptionListResponse>> getBonsDeReception(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (keyword != null && !keyword.trim().isEmpty()) {
            return ResponseEntity
                    .ok(bonDeReceptionService.searchBonsDeReception(keyword.trim(), page, size).map(BonDeReceptionListResponse::from));
        }
        return ResponseEntity.ok(bonDeReceptionService.getAllBonsDeReception(page, size).map(BonDeReceptionListResponse::from));
    }

    @PreAuthorize("@garageAccess.allowed('GOODS_RECEIPT_READ')")
    @GetMapping("/search")
    @Operation(summary = "Rechercher des bons de réception")
    public ResponseEntity<?> search(
            @RequestParam String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        if (page != null && size != null) {
            return ResponseEntity.ok(bonDeReceptionService.search(keyword.trim(), page, size).map(BonDeReceptionListResponse::from));
        }
        return ResponseEntity.ok(bonDeReceptionService.search(keyword).stream().map(BonDeReceptionListResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('GOODS_RECEIPT_READ')")
    @GetMapping("/recent")
    @Operation(summary = "Récupérer les bons de réception récents")
    public ResponseEntity<List<BonDeReceptionListResponse>> getRecent() {
        return ResponseEntity.ok(bonDeReceptionService.getRecentBonsDeReception().stream().map(BonDeReceptionListResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('GOODS_RECEIPT_DELETE')")
    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un bon de réception")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        bonDeReceptionService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("@garageAccess.allowed('GOODS_RECEIPT_READ')")
    @GetMapping("/{id}/pdf")
    @Operation(summary = "Générer le PDF d'un bon de réception")
    public ResponseEntity<byte[]> generatePdf(@PathVariable Long id, @RequestParam(defaultValue = "AVEC_ENTETE") String layoutKey) {
        try {
            byte[] pdfBytes = bonDeReceptionService.generatePdf(id, layoutKey);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDispositionFormData("attachment", "BR_" + id + "_" + layoutKey.toLowerCase() + ".pdf");
            return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
        } catch (UnsupportedOperationException e) {
            return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
        }
    }
}
