package sn.oas.facturation.features.client.controller;

import sn.oas.facturation.shared.exception.ApiErrorMessages;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.dto.ClientCreateRequest;
import sn.oas.facturation.features.client.dto.ClientCreateResponse;
import sn.oas.facturation.features.client.dto.ClientListResponse;
import sn.oas.facturation.features.client.dto.ClientFideleRequest;
import sn.oas.facturation.features.client.dto.ClientUpdateRequest;
import sn.oas.facturation.features.client.service.ClientService;
import sn.oas.facturation.features.client.service.CompteClientService;
import sn.oas.facturation.features.client.dto.CompteClientRequest;
import sn.oas.facturation.features.client.dto.CompteClientResponse;
import sn.oas.facturation.features.client.dto.SyntheseFinanciereClientResponse;
import sn.oas.facturation.features.client.dto.AlimentationPortefeuilleRequest;
import sn.oas.facturation.features.client.dto.PortefeuilleClientResponse;
import sn.oas.facturation.features.client.dto.RemiseClientRequest;
import sn.oas.facturation.features.auth.service.AuthService;
import sn.oas.facturation.features.client.service.PortefeuilleClientService;
import sn.oas.facturation.security.RoleAuthorities;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/clients")
@RequiredArgsConstructor
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('MASTER','SUPER_AGENT','AGENT','CHEF_ATELIER','AGENT_MAGASIN')")
@Tag(name = "Clients", description = "API pour la gestion des clients")
public class ClientController {

    private final ClientService clientService;
    private final AuthService authService;
    private final CompteClientService compteClientService;
    private final sn.oas.facturation.features.recu.service.RecuService recuService;
    private final PortefeuilleClientService portefeuilleClientService;

    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_READ')")
    @Operation(summary = "Lister tous les clients ou rechercher par mot-clé")
    public ResponseEntity<?> listClients(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (keyword != null && !keyword.trim().isEmpty()) {
            return ResponseEntity.ok(toResponsePage(clientService.searchClients(keyword.trim(), page, size)));
        }
        return ResponseEntity.ok(toResponsePage(clientService.getAllClients(page, size)));
    }

    @GetMapping("/archived")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_READ')")
    @Operation(summary = "Lister les clients archivés (paginé et trié par dernier modifié)")
    public ResponseEntity<?> listArchivedClients(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(toResponsePage(clientService.getArchivedClients(page, size)));
    }

    @GetMapping("/me")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('CLIENT')")
    @Operation(summary = "Récupérer le profil du client connecté")
    public ResponseEntity<ClientListResponse> getProfile() {
        return ResponseEntity.ok(toResponse(clientService.getClientConnecte()));
    }

    @GetMapping("/recent")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_READ')")
    @Operation(summary = "Récupérer les clients récents")
    public ResponseEntity<?> getRecentClients() {
        return ResponseEntity.ok(toResponseList(clientService.getRecentClients()));
    }

    @GetMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_READ')")
    @Operation(summary = "Récupérer un client par son ID")
    public ResponseEntity<?> getClientById(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(toResponse(clientService.getClientById(id)));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(ApiErrorMessages.publicMessage(e));
        }
    }

    @PostMapping({"", "/create"})
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_CREATE')")
    @Operation(summary = "Créer un nouveau client")
    public ResponseEntity<ClientCreateResponse> createClient(@RequestBody @Valid ClientCreateRequest request) {
        ClientCreateResponse response = clientService.createClient(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('CLIENT') or @garageAccess.allowed('CUSTOMER_UPDATE')")
    @Operation(summary = "Mettre à jour un client")
    public ResponseEntity<?> updateClient(@PathVariable Long id, @RequestBody @Valid ClientUpdateRequest request) {
        boolean clientConnecte = RoleAuthorities.hasRole(
                SecurityContextHolder.getContext().getAuthentication(), "CLIENT");
        if (clientConnecte && !id.equals(clientService.getClientConnecte().getId())) {
            throw new org.springframework.security.access.AccessDeniedException("Un client ne peut modifier que son propre profil.");
        }
        try {
            ClientUpdateRequest update = clientConnecte
                    ? new ClientUpdateRequest(request.phone(), request.firstName(), request.lastName(), request.email(),
                            null, null, null, null, null, null)
                    : request;
            Client client = clientService.updateClient(id, update);
            return ResponseEntity.ok(toResponse(client));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(ApiErrorMessages.publicMessage(e));
        }
    }

    @PatchMapping("/{id}/archive")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_ARCHIVE')")
    @Operation(summary = "Archiver un client")
    public ResponseEntity<?> archiveClient(@PathVariable Long id) {
        try {
            clientService.archiveClient(id);
            return ResponseEntity.ok("Client archivé avec succès !");
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(ApiErrorMessages.publicMessage(e));
        }
    }

    @PatchMapping("/{id}/unarchive")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_ARCHIVE')")
    @Operation(summary = "Désarchiver un client")
    public ResponseEntity<?> unarchiveClient(@PathVariable Long id) {
        try {
            clientService.unarchiveClient(id);
            return ResponseEntity.ok("Client désarchivé avec succès !");
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(ApiErrorMessages.publicMessage(e));
        }
    }

    @DeleteMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_DELETE')")
    @Operation(summary = "Supprimer un client")
    public ResponseEntity<?> deleteClient(@PathVariable Long id) {
        try {
            clientService.deleteClient(id);
            return ResponseEntity.ok("Client supprimé avec succès !");
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(ApiErrorMessages.publicMessage(e));
        }
    }

    @PatchMapping("/{id}/anonymize")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_ANONYMIZE')")
    @Operation(summary = "Anonymiser un client pour respecter le RGPD")
    public ResponseEntity<?> anonymizeClient(@PathVariable Long id) {
        try {
            clientService.anonymizeClient(id);
            return ResponseEntity.ok("Client anonymisé avec succès (RGPD) !");
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(ApiErrorMessages.publicMessage(e));
        }
    }

    @PatchMapping("/{id}/fidele")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_UPDATE')")
    @Operation(summary = "Passer un client en fidèle ou mettre à jour ses paramètres")
    public ResponseEntity<?> updateClientFideleConfig(@PathVariable Long id, @RequestBody ClientFideleRequest request) {
        clientService.updateClientFideleConfig(id, request);
        return ResponseEntity.ok("Configuration du client fidèle mise à jour avec succès !");
    }

    @DeleteMapping("/{id}/fidele")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_UPDATE')")
    @Operation(summary = "Retirer le statut de client fidèle")
    public ResponseEntity<?> removeClientFidele(@PathVariable Long id) {
        clientService.removeClientFidele(id);
        return ResponseEntity.ok("Statut client fidèle retiré avec succès !");
    }

    @PutMapping("/{id}/remise")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_FINANCE_UPDATE')")
    @Operation(summary = "Configurer la remise commerciale d'un client")
    public ResponseEntity<ClientListResponse> configurerRemise(@PathVariable Long id,
            @RequestBody @Valid RemiseClientRequest request) {
        return ResponseEntity.ok(toResponse(clientService.configurerRemise(id, request.montantRemise())));
    }

    @GetMapping("/{id}/portefeuille-prepaye")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_WALLET_READ')")
    @Operation(summary = "Consulter le solde prépayé et son historique")
    public ResponseEntity<PortefeuilleClientResponse> lirePortefeuille(@PathVariable Long id) {
        return ResponseEntity.ok(portefeuilleClientService.lire(id));
    }

    @PostMapping("/{id}/portefeuille-prepaye/alimentations")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_WALLET_FUND')")
    @Operation(summary = "Enregistrer un encaissement sur le reçu du client")
    public ResponseEntity<PortefeuilleClientResponse> alimenterPortefeuille(@PathVariable Long id,
            @RequestBody @Valid AlimentationPortefeuilleRequest request) {
        String mode = request.modePaiement() == null || request.modePaiement().isBlank() ? "ESPECE"
                : request.modePaiement().trim().toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("ESPECE", "CHEQUE", "VIREMENT", "CARTE", "AUTRE").contains(mode)) {
            throw new sn.oas.facturation.shared.exception.BadRequestException("Mode de versement invalide.");
        }
        recuService.verserPourClient(id, new sn.oas.facturation.features.recu.dto.VersementClientRequest(
                request.montant(), mode, request.commentaire()));
        return ResponseEntity.ok(portefeuilleClientService.lire(id));
    }

    @GetMapping("/{id}/compte-financier")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_FINANCE_READ')")
    @Operation(summary = "Consulter les conditions financières d'un client")
    public ResponseEntity<CompteClientResponse> getCompteFinancier(@PathVariable Long id) {
        return ResponseEntity.ok(compteClientService.lire(id));
    }

    @GetMapping("/{id}/synthese-financiere")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_FINANCE_READ')")
    @Operation(summary = "Consulter le plafond, l'encours et les échéances impayées d'un client")
    public ResponseEntity<SyntheseFinanciereClientResponse> getSyntheseFinanciere(@PathVariable Long id) {
        return ResponseEntity.ok(compteClientService.lireSynthese(id));
    }

    @PutMapping("/{id}/compte-financier")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_FINANCE_UPDATE')")
    @Operation(summary = "Ouvrir ou mettre à jour le compte financier d'une entreprise")
    public ResponseEntity<CompteClientResponse> configurerCompteFinancier(@PathVariable Long id, @RequestBody @Valid CompteClientRequest request) {
        return ResponseEntity.ok(compteClientService.configurer(id, request));
    }

    @DeleteMapping("/{id}/compte-financier")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_FINANCE_UPDATE')")
    @Operation(summary = "Désactiver le compte sans effacer l'historique financier")
    public ResponseEntity<Void> desactiverCompteFinancier(@PathVariable Long id) {
        compteClientService.desactiver(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/conditions-financieres")
    @org.springframework.security.access.prepost.PreAuthorize("@garageAccess.allowed('CUSTOMER_FINANCE_UPDATE')")
    @Operation(summary = "Définir le plafond et l'échéance applicables à tout type de client")
    public ResponseEntity<ClientListResponse> updateConditionsFinancieres(@PathVariable Long id,
            @RequestBody @Valid sn.oas.facturation.features.client.dto.ConditionsFinancieresRequest request) {
        return ResponseEntity.ok(toResponse(clientService.updateConditionsFinancieres(id, request)));
    }

    private Page<ClientListResponse> toResponsePage(Page<Client> page) {
        Map<Long, Integer> counts = clientService.getVehicleCounts(page.getContent().stream().map(Client::getId).toList());
        return page.map(client -> ClientListResponse.from(client, counts.getOrDefault(client.getId(), 0)));
    }

    private List<ClientListResponse> toResponseList(List<Client> clients) {
        Map<Long, Integer> counts = clientService.getVehicleCounts(clients.stream().map(Client::getId).toList());
        return clients.stream().map(client -> ClientListResponse.from(client, counts.getOrDefault(client.getId(), 0))).toList();
    }

    private ClientListResponse toResponse(Client client) {
        Map<Long, Integer> counts = clientService.getVehicleCounts(List.of(client.getId()));
        return ClientListResponse.from(client, counts.getOrDefault(client.getId(), 0));
    }
}
