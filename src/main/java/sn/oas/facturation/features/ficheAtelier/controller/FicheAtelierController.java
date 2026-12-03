package sn.oas.facturation.features.ficheAtelier.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import sn.oas.facturation.features.ficheAtelier.dto.FicheAtelierDetailsResponse;
import sn.oas.facturation.features.ficheAtelier.dto.FicheAtelierListResponse;
import sn.oas.facturation.features.ficheAtelier.dto.FicheAtelierRequest;
import sn.oas.facturation.features.ficheAtelier.service.FicheAtelierService;
import sn.oas.facturation.features.ficheAtelier.service.FicheAtelierPdfService;

import java.util.Map;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;

@RestController
@RequestMapping("/api/fiches-atelier")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('AGENT', 'SUPER_AGENT', 'MASTER', 'CHEF_ATELIER', 'AGENT_MAGASIN')")
public class FicheAtelierController {

    private final FicheAtelierService ficheAtelierService;
    private final FicheAtelierPdfService ficheAtelierPdfService;

    @GetMapping(value = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("@garageAccess.allowed('WORKSHOP_SHEET_READ')")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        byte[] pdf = ficheAtelierPdfService.generer(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=fiche-atelier-" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @PostMapping
    @PreAuthorize("@garageAccess.allowed('WORKSHOP_SHEET_CREATE')")
    public ResponseEntity<FicheAtelierDetailsResponse> create(@Valid @RequestBody FicheAtelierRequest request) {
        return new ResponseEntity<>(FicheAtelierDetailsResponse.from(ficheAtelierService.create(request)), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('WORKSHOP_SHEET_UPDATE')")
    public ResponseEntity<FicheAtelierDetailsResponse> update(@PathVariable Long id,
            @Valid @RequestBody FicheAtelierRequest request) {
        return ResponseEntity.ok(FicheAtelierDetailsResponse.from(ficheAtelierService.update(id, request)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('WORKSHOP_SHEET_READ')")
    public ResponseEntity<FicheAtelierDetailsResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(FicheAtelierDetailsResponse.from(ficheAtelierService.getById(id)));
    }

    @GetMapping("/rendezvous/{rendezVousId}")
    @PreAuthorize("@garageAccess.allowed('WORKSHOP_SHEET_READ')")
    public ResponseEntity<FicheAtelierDetailsResponse> getByRendezVousId(@PathVariable Long rendezVousId) {
        var fiche = ficheAtelierService.getByRendezVousId(rendezVousId);
        if (fiche == null) {
            throw new ResourceNotFoundException("Fiche atelier introuvable pour le rendez-vous : " + rendezVousId);
        }
        return ResponseEntity.ok(FicheAtelierDetailsResponse.from(fiche));
    }

    @GetMapping
    @PreAuthorize("@garageAccess.allowed('WORKSHOP_SHEET_READ')")
    public ResponseEntity<Page<FicheAtelierListResponse>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(ficheAtelierService.getAll(page, size).map(FicheAtelierListResponse::from));
    }

    @GetMapping("/check-vehicule/{vehiculeId}")
    @PreAuthorize("@garageAccess.allowed('WORKSHOP_SHEET_READ')")
    public ResponseEntity<Map<String, Object>> checkVehicule(@PathVariable Long vehiculeId) {
        boolean bloque = ficheAtelierService.isVehiculeEnReparationNonLivre(vehiculeId);
        return ResponseEntity.ok(Map.of(
                "eligible", !bloque,
                "bloque", bloque,
                "message", bloque ? "Ce véhicule a un ordre de réparation en cours non encore livré." : "Véhicule disponible."
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('WORKSHOP_SHEET_DELETE')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        ficheAtelierService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/signature-sortie")
    @PreAuthorize("@garageAccess.allowed('WORKSHOP_SHEET_HANDOVER')")
    public ResponseEntity<FicheAtelierDetailsResponse> signForExit(@PathVariable Long id,
            @RequestBody Map<String, String> request) {
        String signature = request.get("signature");
        if (signature == null || signature.trim().isEmpty()) {
            return ResponseEntity.badRequest().build();
        }
        try {
            return ResponseEntity.ok(FicheAtelierDetailsResponse.from(ficheAtelierService.signForExit(id, signature)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
    }
}
