package sn.oas.facturation.features.notification.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.oas.facturation.features.notification.data.entity.ClientEmailTemplateConfig;
import sn.oas.facturation.features.notification.dto.ClientEmailTemplateUpdateRequest;
import sn.oas.facturation.features.notification.repository.ClientEmailTemplateConfigRepository;
import sn.oas.facturation.features.notification.service.ClientEmailTemplateDefaults;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;

import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/email-templates")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPER_AGENT', 'MASTER')")
@Tag(name = "Modèles de messages email", description = "Paramétrage des messages envoyés aux clients (garantie, restitution, factures, proformas, etc.)")
public class ClientEmailTemplateController {

    private final ClientEmailTemplateConfigRepository repository;

    @GetMapping
    @Operation(summary = "Lister tous les modèles de messages email paramétrables")
    public ResponseEntity<List<ClientEmailTemplateConfig>> list() {
        List<ClientEmailTemplateConfig> saved = repository.findAllByOrderByCodeAsc();
        if (saved.size() == ClientEmailTemplateDefaults.all().size()) {
            return ResponseEntity.ok(saved);
        }
        // Complète si un nouveau modèle par défaut vient d'être ajouté
        for (ClientEmailTemplateConfig def : ClientEmailTemplateDefaults.all().values()) {
            if (!repository.existsById(def.getCode())) {
                repository.save(ClientEmailTemplateDefaults.getDefault(def.getCode()));
            }
        }
        return ResponseEntity.ok(repository.findAllByOrderByCodeAsc());
    }

    @GetMapping("/{code}")
    @Operation(summary = "Récupérer un modèle de message email par son code")
    public ResponseEntity<ClientEmailTemplateConfig> getByCode(@PathVariable String code) {
        return ResponseEntity.ok(findOrInit(code));
    }

    @PutMapping("/{code}")
    @Operation(summary = "Modifier le texte d'un modèle de message email")
    public ResponseEntity<ClientEmailTemplateConfig> update(
            @PathVariable String code,
            @Valid @RequestBody ClientEmailTemplateUpdateRequest request) {
        ClientEmailTemplateConfig config = findOrInit(code);
        config.setEyebrow(request.eyebrow().trim());
        config.setTitle(request.title().trim());
        config.setIntro(request.intro().trim());
        config.setSectionTitle(request.sectionTitle().trim());
        config.setSectionBody(request.sectionBody().trim());
        config.setFooterNote(request.footerNote().trim());
        return ResponseEntity.ok(repository.save(config));
    }

    @PostMapping("/{code}/reset")
    @Operation(summary = "Réinitialiser un modèle de message email à son texte par défaut")
    public ResponseEntity<ClientEmailTemplateConfig> reset(@PathVariable String code) {
        String normalized = normalizeCode(code);
        ClientEmailTemplateConfig def = ClientEmailTemplateDefaults.getDefault(normalized);
        if (def == null) {
            throw new ResourceNotFoundException("Modèle de message introuvable : " + code);
        }
        return ResponseEntity.ok(repository.save(def));
    }

    private ClientEmailTemplateConfig findOrInit(String code) {
        String normalized = normalizeCode(code);
        return repository.findById(normalized).orElseGet(() -> {
            ClientEmailTemplateConfig def = ClientEmailTemplateDefaults.getDefault(normalized);
            if (def == null) {
                throw new ResourceNotFoundException("Modèle de message introuvable : " + code);
            }
            return repository.save(def);
        });
    }

    private String normalizeCode(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }
}
