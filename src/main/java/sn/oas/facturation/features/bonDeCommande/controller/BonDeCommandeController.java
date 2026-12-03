package sn.oas.facturation.features.bonDeCommande.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import sn.oas.facturation.features.bonDeCommande.dto.BonDeCommandeCreateRequest;
import sn.oas.facturation.features.bonDeCommande.dto.BonDeCommandeListResponse;
import sn.oas.facturation.features.bonDeCommande.dto.ReceptionBonDeCommandeRequest;
import sn.oas.facturation.features.bonDeCommande.dto.BonDeCommandeResponse;
import sn.oas.facturation.features.bonDeCommande.dto.BonDeCommandeUpdateRequest;
import sn.oas.facturation.features.bonDeCommande.service.BonDeCommandeService;
import jakarta.validation.Valid;

import java.util.List;

@RestController
@RequestMapping("/api/bons-de-commande")
@RequiredArgsConstructor
@CrossOrigin(origins = "*", maxAge = 3600)
@Tag(name = "Bons de commande", description = "API pour la gestion des bons de commande")
public class BonDeCommandeController {

    private final BonDeCommandeService bonDeCommandeService;

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_CREATE')")
    @PostMapping
    @Operation(summary = "Créer un nouveau bon de commande")
    public ResponseEntity<BonDeCommandeResponse> create(@Valid @RequestBody BonDeCommandeCreateRequest request) {
        return new ResponseEntity<>(BonDeCommandeResponse.from(bonDeCommandeService.create(request)), HttpStatus.CREATED);
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_UPDATE')")
    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour un bon de commande")
    public ResponseEntity<BonDeCommandeResponse> update(@PathVariable Long id, @Valid @RequestBody BonDeCommandeUpdateRequest request) {
        return ResponseEntity.ok(BonDeCommandeResponse.from(bonDeCommandeService.update(id, request)));
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_READ')")
    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un bon de commande par son ID")
    public ResponseEntity<BonDeCommandeResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(BonDeCommandeResponse.from(bonDeCommandeService.getById(id)));
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_READ')")
    @GetMapping
    @Operation(summary = "Lister tous les bons de commande ou rechercher par mot-clé")
    public ResponseEntity<?> getAll(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (keyword != null && !keyword.trim().isEmpty()) {
            return ResponseEntity.ok(bonDeCommandeService.search(keyword.trim(), page, size).map(BonDeCommandeListResponse::from));
        }
        return ResponseEntity.ok(bonDeCommandeService.getAll(page, size).map(BonDeCommandeListResponse::from));
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_READ')")
    @GetMapping("/search")
    @Operation(summary = "Rechercher des bons de commande")
    public ResponseEntity<List<BonDeCommandeListResponse>> search(@RequestParam String keyword) {
        return ResponseEntity.ok(bonDeCommandeService.search(keyword).stream().map(BonDeCommandeListResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_READ')")
    @GetMapping("/recent")
    @Operation(summary = "Récupérer les bons de commande récents")
    public ResponseEntity<List<BonDeCommandeListResponse>> getRecentBonDeCommandes() {
        return ResponseEntity.ok(bonDeCommandeService.getRecentBonDeCommandes().stream().map(BonDeCommandeListResponse::from).toList());
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_SEND')")
    @PostMapping("/{id}/envoyer")
    @Operation(summary = "Envoyer un bon de commande")
    public ResponseEntity<BonDeCommandeResponse> envoyer(@PathVariable Long id) {
        return ResponseEntity.ok(BonDeCommandeResponse.from(bonDeCommandeService.envoyer(id)));
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_RECEIVE')")
    @PostMapping("/{id}/receptionner")
    @Operation(summary = "Réceptionner un bon de commande")
    public ResponseEntity<BonDeCommandeResponse> receptionner(@PathVariable Long id) {
        return ResponseEntity.ok(BonDeCommandeResponse.from(bonDeCommandeService.receptionner(id)));
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_RECEIVE')")
    @PostMapping({"/{id}/receptionner-reception", "/{id}/receptionner-livraison"})
    @Operation(summary = "Réceptionner un bon de commande avec les quantités du bon de réception")
    public ResponseEntity<BonDeCommandeResponse> receptionnerAvecReception(
            @PathVariable Long id,
            @RequestBody ReceptionBonDeCommandeRequest request) {
        return ResponseEntity.ok(BonDeCommandeResponse.from(bonDeCommandeService.receptionnerAvecQuantites(id, request)));
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_UPDATE')")
    @PostMapping("/{id}/assigner-fournisseur")
    @Operation(summary = "Assigner un fournisseur à un bon de commande en attente")
    public ResponseEntity<BonDeCommandeResponse> assignerFournisseur(
            @PathVariable Long id,
            @RequestParam Long fournisseurId) {
        return ResponseEntity.ok(BonDeCommandeResponse.from(bonDeCommandeService.assignerFournisseur(id, fournisseurId)));
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_CANCEL')")
    @PostMapping("/{id}/annuler")
    @Operation(summary = "Annuler un bon de commande")
    public ResponseEntity<BonDeCommandeResponse> annuler(@PathVariable Long id) {
        return ResponseEntity.ok(BonDeCommandeResponse.from(bonDeCommandeService.annuler(id)));
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_DELETE')")
    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un bon de commande")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        bonDeCommandeService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("@garageAccess.allowed('PURCHASE_ORDER_READ')")
    @GetMapping("/{id}/pdf")
    @Operation(summary = "Générer le PDF d'un bon de commande")
    public ResponseEntity<byte[]> genererPdf(@PathVariable Long id, @RequestParam(defaultValue = "AVEC_ENTETE") String layoutKey) {
        byte[] pdfBytes = bonDeCommandeService.generatePdf(id, layoutKey);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("attachment", "bon_de_commande_" + id + "_" + layoutKey.toLowerCase() + ".pdf");
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");

        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }
}
