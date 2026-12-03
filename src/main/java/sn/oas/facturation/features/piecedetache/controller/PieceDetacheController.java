package sn.oas.facturation.features.piecedetache.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import sn.oas.facturation.features.piecedetache.data.entity.PieceDetache;
import sn.oas.facturation.features.piecedetache.data.enums.TypeMouvement;
import sn.oas.facturation.features.piecedetache.data.enums.StatutPiece;
import sn.oas.facturation.features.piecedetache.data.enums.TypePiece;
import sn.oas.facturation.features.piecedetache.dto.PieceDetacheListResponse;
import sn.oas.facturation.features.piecedetache.dto.PieceDetacheRequest;
import sn.oas.facturation.features.piecedetache.dto.PieceMouvementListResponse;
import sn.oas.facturation.features.piecedetache.dto.PieceStatsResponse;
import sn.oas.facturation.features.piecedetache.service.PieceDetacheService;
import sn.oas.facturation.features.piecedetache.service.StockService;

import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import java.util.List;

@Slf4j
@Tag(name = "Pièces détachées", description = "CRUD des pièces détachées (PDP, PDG, PDS) et historique des mouvements")
@RestController
@RequestMapping("/api/pieces-detachees")
@RequiredArgsConstructor
public class PieceDetacheController {

    private final PieceDetacheService pieceDetacheService;
    private final StockService stockService;

    @Operation(summary = "Lister les pièces", description = "Retourne toutes les pièces. Filtrable par mot-clé, type, statut, dépôt (ID ou nom) avec pagination.")
    @ApiResponse(responseCode = "200", description = "Liste retournée avec succès")
    @GetMapping
    @PreAuthorize("@garageAccess.allowed('PART_READ')")
    public ResponseEntity<Page<PieceDetacheListResponse>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String statut,
            @RequestParam(required = false) Long depotId,
            @RequestParam(required = false) String depot,
            @RequestParam(required = false) String depotNom,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        TypePiece parsedType = null;
        if (type != null && !type.isBlank()) {
            try {
                parsedType = TypePiece.valueOf(type.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {}
        }

        StatutPiece parsedStatut = null;
        if (statut != null && !statut.isBlank()) {
            try {
                parsedStatut = StatutPiece.valueOf(statut.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {}
        }

        Long resolvedDepotId = depotId;
        String resolvedDepotNom = depotNom;
        if (resolvedDepotId == null && depot != null && !depot.isBlank()) {
            if (depot.trim().matches("\\d+")) {
                resolvedDepotId = Long.parseLong(depot.trim());
            } else {
                resolvedDepotNom = depot.trim();
            }
        }

        return ResponseEntity.ok(
                pieceDetacheService.getPieces(parsedType, parsedStatut, resolvedDepotId, resolvedDepotNom, keyword != null ? keyword.trim() : null, page, size)
                        .map(PieceDetacheListResponse::from)
        );
    }

    @Operation(summary = "Lister les pièces d'un dépôt", description = "Retourne toutes les pièces d'un dépôt spécifique avec ou sans pagination.")
    @GetMapping("/depot/{depotId}")
    @PreAuthorize("@garageAccess.allowed('PART_READ')")
    public ResponseEntity<?> getByDepotId(
            @PathVariable Long depotId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        if (page != null && size != null) {
            return ResponseEntity.ok(pieceDetacheService.filterByDepot(depotId, page, size).map(PieceDetacheListResponse::from));
        }
        return ResponseEntity.ok(pieceDetacheService.filterByDepot(depotId).stream().map(PieceDetacheListResponse::from).toList());
    }

    @Operation(summary = "Statistiques des pièces détachées", description = "Retourne le nombre total d'articles, la valeur totale du stock, les stocks critiques et les ruptures.")
    @ApiResponse(responseCode = "200", description = "Statistiques récupérées avec succès")
    @GetMapping("/stats")
    @PreAuthorize("@garageAccess.allowed('PART_READ')")
    public ResponseEntity<PieceStatsResponse> getStats() {
        return ResponseEntity.ok(pieceDetacheService.getStats());
    }


    @Operation(summary = "Obtenir une pièce par ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pièce trouvée"),
            @ApiResponse(responseCode = "400", description = "Pièce introuvable")
    })
    @GetMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('PART_READ')")
    public ResponseEntity<?> getById(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(PieceDetacheListResponse.from(pieceDetacheService.getById(id)));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @Operation(summary = "Créer une pièce détachée", description = "Crée une PDP, PDG ou PDS. Le stock magasin et le prix sont obligatoires pour une PDP.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pièce créée avec succès"),
            @ApiResponse(responseCode = "400", description = "Données invalides ou numéro de série déjà existant")
    })
    @PostMapping({"", "/create"})
    @PreAuthorize("@garageAccess.allowed('PART_CREATE')")
    public ResponseEntity<?> create(@RequestBody PieceDetacheRequest request) {
        try {
            return ResponseEntity.ok(PieceDetacheListResponse.from(pieceDetacheService.create(request)));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @Operation(summary = "Mettre à jour une pièce", description = "Met à jour les informations d'une pièce. Les stocks ne sont pas modifiables via cet endpoint.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pièce mise à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides ou pièce introuvable")
    })
    @PutMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('PART_UPDATE')")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody PieceDetacheRequest request) {
        try {
            return ResponseEntity.ok(PieceDetacheListResponse.from(pieceDetacheService.update(id, request)));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @Operation(summary = "Supprimer une pièce détachée")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pièce supprimée"),
            @ApiResponse(responseCode = "400", description = "Pièce introuvable")
    })
    @DeleteMapping("/{id}")
    @PreAuthorize("@garageAccess.allowed('PART_DELETE')")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        try {
            pieceDetacheService.delete(id);
            return ResponseEntity.ok(java.util.Map.of("message", "Pièce détachée supprimée avec succès !"));
        } catch (RuntimeException e) {
            log.error("Erreur lors de la suppression de la pièce {}: {}", id, e.getMessage(), e);
            return ResponseEntity.badRequest()
                    .body(java.util.Map.of("message", e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

    @Operation(summary = "Restaurer une pièce archivée")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pièce restaurée"),
            @ApiResponse(responseCode = "400", description = "Pièce introuvable")
    })
    @PutMapping("/{id}/restore")
    @PreAuthorize("@garageAccess.allowed('PART_ARCHIVE')")
    public ResponseEntity<?> restore(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(PieceDetacheListResponse.from(pieceDetacheService.restore(id)));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", e.getMessage()));
        }
    }

    @Operation(summary = "Historique des mouvements d'une pièce", description = "Retourne tous les mouvements d'une PDP avec pagination, filtrables par type (ENTREE, SORTIE, AJUSTEMENT, INVENTAIRE).")
    @ApiResponse(responseCode = "200", description = "Historique retourné")
    @GetMapping({"/{pieceId}/historique", "/historique/{pieceId}"})
    @PreAuthorize("@garageAccess.allowed('PART_HISTORY')")
    public ResponseEntity<Page<PieceMouvementListResponse>> historiquePiece(
            @PathVariable Long pieceId,
            @RequestParam(required = false) TypeMouvement type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (type != null) {
            return ResponseEntity.ok(stockService.getHistoriquePieceByType(pieceId, type, page, size).map(PieceMouvementListResponse::from));
        }
        return ResponseEntity.ok(stockService.getHistoriquePiece(pieceId, page, size).map(PieceMouvementListResponse::from));
    }

    @Operation(summary = "Historique global des mouvements", description = "Retourne tous les mouvements de stock sur une période donnée avec pagination, avec possibilité de filtrer par mot-clé, pièce, catégorie ou type de mouvement.")
    @ApiResponse(responseCode = "200", description = "Historique retourné")
    @GetMapping("/historique")
    @PreAuthorize("@garageAccess.allowed('PART_HISTORY')")
    public ResponseEntity<Page<PieceMouvementListResponse>> historiqueGlobal(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime debut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fin,
            @RequestParam(required = false) Long pieceId,
            @RequestParam(required = false) String categorie,
            @RequestParam(required = false) TypeMouvement type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(stockService.getHistoriqueGlobal(keyword, debut, fin, pieceId, categorie, type, page, size).map(PieceMouvementListResponse::from));
    }
}
