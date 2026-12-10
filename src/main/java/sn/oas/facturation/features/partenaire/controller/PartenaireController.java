package sn.oas.facturation.features.partenaire.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import sn.oas.facturation.features.partenaire.dto.PartenaireRequest;
import sn.oas.facturation.features.partenaire.dto.PartenaireResponse;
import sn.oas.facturation.features.partenaire.service.PartenaireService;
import lombok.RequiredArgsConstructor;

import java.util.List;

@RestController
@RequestMapping("/api/partenaires")
@RequiredArgsConstructor
public class PartenaireController {

    private final PartenaireService partenaireService;

    @GetMapping
    public ResponseEntity<?> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(partenaireService.getAllPartenaires(page, size).map(PartenaireResponse::from));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PartenaireResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(PartenaireResponse.from(partenaireService.getPartenaireById(id)));
    }

    @PostMapping({"", "/create"})
    @PreAuthorize("hasAnyRole('SUPER_AGENT', 'MASTER')")
    public ResponseEntity<PartenaireResponse> create(@RequestBody PartenaireRequest request) {
        return ResponseEntity.ok(PartenaireResponse.from(partenaireService.createPartenaire(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_AGENT', 'MASTER')")
    public ResponseEntity<PartenaireResponse> update(@PathVariable Long id, @RequestBody PartenaireRequest request) {
        return ResponseEntity.ok(PartenaireResponse.from(partenaireService.updatePartenaire(id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_AGENT', 'MASTER')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        partenaireService.deletePartenaire(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/archive")
    @PreAuthorize("hasAnyRole('SUPER_AGENT', 'MASTER')")
    public ResponseEntity<PartenaireResponse> archive(@PathVariable Long id) {
        return ResponseEntity.ok(PartenaireResponse.from(partenaireService.archivePartenaire(id)));
    }

    @PatchMapping("/{id}/unarchive")
    @PreAuthorize("hasAnyRole('SUPER_AGENT', 'MASTER')")
    public ResponseEntity<PartenaireResponse> unarchive(@PathVariable Long id) {
        return ResponseEntity.ok(PartenaireResponse.from(partenaireService.unarchivePartenaire(id)));
    }
}
