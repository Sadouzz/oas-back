package sn.oas.facturation.features.technicien.controller;

import sn.oas.facturation.shared.exception.ApiErrorMessages;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;

import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.technicien.data.enums.SpecialiteTechnicien;
import sn.oas.facturation.features.technicien.dto.TechnicienListResponse;
import sn.oas.facturation.features.technicien.dto.TechnicienRequest;
import sn.oas.facturation.features.technicien.service.TechnicienService;

import java.util.List;
import java.util.Map;

/**
 * CRUD staff des comptes Technicien (écran gestion/techniciens). Même niveau de protection
 * que l'ancien module mecanicien/ qu'il remplace : restreint uniquement par le garde de rôle
 * frontend (SUPER_AGENT, MASTER, CHEF_ATELIER) — pas de règle backend dédiée dans
 * WebSecurityConfig au-delà de "authentifié", comme c'était déjà le cas pour /api/mecaniciens.
 */
@RestController
@RequestMapping("/api/techniciens")
@RequiredArgsConstructor
@Tag(name = "Techniciens", description = "API pour la gestion des comptes technicien")
public class TechnicienController {

    private final TechnicienService technicienService;

    @GetMapping
    @PreAuthorize("@garageAccess.allowed('TECHNICIAN_READ')")
    @Operation(summary = "Lister tous les techniciens avec filtres optionnels (mot-clé, spécialité)")
    public ResponseEntity<Page<TechnicienListResponse>> getAllTechniciens(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String specialite,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        SpecialiteTechnicien specEnum = null;
        if (specialite != null && !specialite.trim().isEmpty()) {
            specEnum = SpecialiteTechnicien.fromString(specialite);
            if (specEnum == null) {
                return ResponseEntity.ok(Page.empty());
            }
        }

        return ResponseEntity.ok(technicienService.getAllTechniciens(keyword, specEnum, page, size)
                .map(TechnicienListResponse::from));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('TECHNICIAN_READ')")
    @Operation(summary = "Récupérer un technicien par son ID")
    public ResponseEntity<?> getTechnicienById(@PathVariable Long id) {
        try {
            Technicien technicien = technicienService.getTechnicienById(id)
                    .orElseThrow(() -> new RuntimeException("Technicien non trouvé"));
            return ResponseEntity.ok(TechnicienListResponse.from(technicien));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PostMapping({"", "/create"})
    @PreAuthorize("hasAnyRole('SUPER_AGENT', 'MASTER') and @garageAccess.allowed('TECHNICIAN_CREATE')")
    @Operation(summary = "Créer un nouveau compte technicien")
    public ResponseEntity<?> createTechnicien(@RequestBody @Valid TechnicienRequest request) {
        try {
            technicienService.createTechnicien(request);
            return ResponseEntity.ok(Map.of("message", "Compte technicien créé avec succès !"));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('TECHNICIAN_UPDATE')")
    @Operation(summary = "Mettre à jour un technicien")
    public ResponseEntity<?> updateTechnicien(@PathVariable Long id, @RequestBody @Valid TechnicienRequest request) {
        try {
            Technicien technicien = technicienService.updateTechnicien(id, request);
            return ResponseEntity.ok(TechnicienListResponse.from(technicien));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('TECHNICIAN_DELETE')")
    @Operation(summary = "Supprimer un technicien")
    public ResponseEntity<?> deleteTechnicien(@PathVariable Long id) {
        try {
            technicienService.deleteTechnicien(id);
            return ResponseEntity.ok(Map.of("message", "Technicien supprimé avec succès !"));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", ApiErrorMessages.publicMessage(e)));
        }
    }
}
