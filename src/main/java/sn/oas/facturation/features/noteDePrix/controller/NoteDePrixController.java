package sn.oas.facturation.features.noteDePrix.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import sn.oas.facturation.features.noteDePrix.dto.NoteDePrixListResponse;
import sn.oas.facturation.features.noteDePrix.dto.NoteDePrixRequest;
import sn.oas.facturation.features.noteDePrix.dto.NoteDePrixResponse;
import sn.oas.facturation.features.noteDePrix.dto.PaiementNoteDePrixRequest;
import sn.oas.facturation.features.noteDePrix.dto.PaiementNoteDePrixResponse;
import sn.oas.facturation.features.noteDePrix.service.NoteDePrixService;

import java.util.List;

@RestController
@RequestMapping({"/api/notes-prix", "/api/notes-de-prix"})
@RequiredArgsConstructor
@Tag(name = "Notes de Prix", description = "API pour la gestion des notes de prix (Factures HT)")
public class NoteDePrixController {

    private final NoteDePrixService noteDePrixService;
    private final sn.oas.facturation.features.noteDePrix.service.NoteDePrixPdfService noteDePrixPdfService;

    @GetMapping("/{id}/pdf")
    @Operation(summary = "Télécharger le PDF d'une note de prix")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id, @RequestParam(required = false) String layoutKey) {
        byte[] pdf = noteDePrixPdfService.generatePdf(id, layoutKey);
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "inline; filename=note-de-prix-" + id + ".pdf")
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @PostMapping
    @Operation(summary = "Créer une nouvelle note de prix")
    public ResponseEntity<NoteDePrixResponse> createNoteDePrix(@RequestBody NoteDePrixRequest request) {
        return ResponseEntity.ok(NoteDePrixResponse.from(noteDePrixService.createNoteDePrix(request)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour une note de prix")
    public ResponseEntity<NoteDePrixResponse> updateNoteDePrix(@PathVariable Long id, @RequestBody NoteDePrixRequest request) {
        return ResponseEntity.ok(NoteDePrixResponse.from(noteDePrixService.updateNoteDePrix(id, request)));
    }

    @PostMapping("/{id}/paiements")
    @Operation(summary = "Enregistrer un paiement total ou partiel d'une note de prix")
    public ResponseEntity<PaiementNoteDePrixResponse> enregistrerPaiement(
            @PathVariable Long id, @RequestBody PaiementNoteDePrixRequest request) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(noteDePrixService.enregistrerPaiement(id, request));
    }

    @GetMapping("/{id}/paiements")
    @Operation(summary = "Lister les paiements d'une note de prix")
    public ResponseEntity<List<PaiementNoteDePrixResponse>> getPaiements(@PathVariable Long id) {
        return ResponseEntity.ok(noteDePrixService.getPaiements(id));
    }

    @PostMapping("/{id}/valider")
    @Operation(summary = "Valider une note de prix entièrement payée")
    public ResponseEntity<NoteDePrixResponse> valider(@PathVariable Long id) {
        return ResponseEntity.ok(NoteDePrixResponse.from(noteDePrixService.valider(id)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer une note de prix par son ID")
    public ResponseEntity<NoteDePrixResponse> getNoteDePrixById(@PathVariable Long id) {
        return ResponseEntity.ok(NoteDePrixResponse.from(noteDePrixService.getNoteDePrix(id)));
    }

    @GetMapping
    @Operation(summary = "Lister toutes les notes de prix ou rechercher avec filtres et pagination")
    public ResponseEntity<Page<NoteDePrixListResponse>> getAllNotesDePrix(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String numero,
            @RequestParam(required = false) String immatriculation,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) String clientNumero,
            @RequestParam(required = false) String clientMatricule,
            @RequestParam(required = false) String client,
            @RequestParam(required = false) String statut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateDebut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin,
            @RequestParam(required = false) Long ordreReparationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(noteDePrixService.getAllFiltered(
                keyword, numero, immatriculation, clientId, clientNumero, clientMatricule, client,
                statut, dateDebut, dateFin, ordreReparationId, page, size)
                .map(NoteDePrixListResponse::from));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une note de prix")
    public ResponseEntity<Void> deleteNoteDePrix(@PathVariable Long id) {
        noteDePrixService.deleteNoteDePrix(id);
        return ResponseEntity.noContent().build();
    }
}
