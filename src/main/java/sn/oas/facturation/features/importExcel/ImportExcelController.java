package sn.oas.facturation.features.importExcel;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/imports")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('AGENT', 'SUPER_AGENT', 'MASTER', 'CHEF_ATELIER', 'AGENT_MAGASIN')")
@Tag(name = "Imports Excel", description = "Modèles et import en masse des clients, véhicules et pièces")
public class ImportExcelController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ImportExcelService service;

    @GetMapping("/{type}/modele")
    @Operation(summary = "Télécharger le modèle Excel d'import (clients, vehicules ou pieces)")
    public ResponseEntity<byte[]> modele(@PathVariable String type) {
        ImportType importType = ImportType.fromSlug(type);
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("modele-import-" + importType.slug() + ".xlsx", StandardCharsets.UTF_8)
                        .build().toString())
                .body(service.genererModele(importType));
    }

    @PostMapping(value = "/{type}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Importer un fichier Excel (.xlsx) rempli à partir du modèle")
    public ResponseEntity<ImportResultDto> importer(@PathVariable String type,
                                                    @RequestPart("fichier") MultipartFile fichier) {
        return ResponseEntity.ok(service.importer(ImportType.fromSlug(type), fichier));
    }
}
