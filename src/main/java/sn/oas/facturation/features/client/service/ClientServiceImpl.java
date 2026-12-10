package sn.oas.facturation.features.client.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.user.service.UserService;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.data.enums.TypeClient;
import sn.oas.facturation.features.client.dto.ClientCreateRequest;
import sn.oas.facturation.features.client.dto.ClientCreateResponse;
import sn.oas.facturation.features.client.dto.ClientFideleRequest;
import sn.oas.facturation.features.client.dto.ClientUpdateRequest;
import sn.oas.facturation.features.client.repository.ClientRepository;
import sn.oas.facturation.features.client.repository.CompteClientRepository;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.data.enums.TypeUser;
import sn.oas.facturation.features.vehicule.service.VehiculeService;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;
import sn.oas.facturation.shared.validation.PasswordPolicy;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ClientServiceImpl implements ClientService {

    private final ClientRepository clientRepository;
    private final UserService userService;
    private final VehiculeService vehiculeService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CompteClientRepository compteClientRepository;

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Integer> getVehicleCounts(Collection<Long> clientIds) {
        if (clientIds == null || clientIds.isEmpty()) return Map.of();
        return clientRepository.countVehiculesByClientIds(clientIds).stream()
                .collect(Collectors.toMap(
                        ClientRepository.VehicleCountProjection::getClientId,
                        count -> Math.toIntExact(count.getVehicleCount())));
    }

    @Override
    public Page<Client> getAllClients(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(
                Sort.Order.desc("updatedAt").nullsLast(),
                Sort.Order.desc("createdAt").nullsLast(),
                Sort.Order.desc("id")
        ));
        return clientRepository.findAll(pageable);
    }

    @Override
    public List<Client> getAllClients() {
        return clientRepository.findAll(Sort.by(
                Sort.Order.desc("updatedAt").nullsLast(),
                Sort.Order.desc("createdAt").nullsLast(),
                Sort.Order.desc("id")
        ));
    }

    @Override
    public Client getClientById(Long id) {
        return clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));
    }

    @Transactional
    @Override
    /*@Caching(evict = {
        @CacheEvict(value = "dashboard_super_agent", allEntries = true),
        @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public ClientCreateResponse createClient(ClientCreateRequest request) {
        TypeClient clientType = request.typeClient() == null ? TypeClient.PARTICULIER : request.typeClient();
        String contactPhone = clientType == TypeClient.ENTREPRISE && hasText(request.telephoneEntreprise())
                ? request.telephoneEntreprise().trim() : request.phone();
        String contactEmail = clientType == TypeClient.ENTREPRISE && hasText(request.emailEntreprise())
                ? request.emailEntreprise().trim() : request.email();
        if (clientType == TypeClient.ENTREPRISE) {
            requireText(request.raisonSociale(), "La raison sociale est obligatoire pour une entreprise.");
            requireText(request.numeroEntreprise(), "Le NINEA est obligatoire pour une entreprise.");
            requireText(contactEmail, "L'email de l'entreprise est obligatoire.");
            requireText(contactPhone, "Le téléphone de l'entreprise est obligatoire.");
            requireText(request.adresseEntreprise(), "L'adresse de l'entreprise est obligatoire.");
            if (!contactEmail.contains("@")) throw new IllegalArgumentException("L'email de l'entreprise est invalide.");
        }
        // 1. Générer le matricule CLT-XXXXX
        String matricule = generateMatricule();

        // 2. Définir mot de passe sécurisé (fourni ou généré)
        String rawPassword;
        if (request.password() != null && !request.password().isBlank()) {
            PasswordPolicy.validate(request.password());
            rawPassword = request.password();
        } else {
            // This account is created without a user-chosen credential; use a
            // sufficiently long random secret rather than the former 8 characters.
            rawPassword = UUID.randomUUID().toString();
        }
        PasswordPolicy.validate(rawPassword);

        // 3. Créer l'entité Client
        Client client = Client.builder()
                .firstName(request.firstName())
                .lastName(request.lastName())
                .phone(contactPhone)
                .email(contactEmail)
                .adresse(clientType == TypeClient.ENTREPRISE ? request.adresseEntreprise().trim() : request.adresse())
                .matricule(matricule)
                .type(TypeUser.CLIENT)
                .username(request.email() != null && !request.email().isBlank() ? request.email() : request.phone())
                .password(passwordEncoder.encode(rawPassword))
                .enabled(true)
                .typeClient(clientType)
                .raisonSociale(clientType == TypeClient.ENTREPRISE ? request.raisonSociale().trim() : null)
                .numeroEntreprise(clientType == TypeClient.ENTREPRISE ? request.numeroEntreprise().trim() : null)
                .emailEntreprise(clientType == TypeClient.ENTREPRISE ? contactEmail : null)
                .adresseEntreprise(clientType == TypeClient.ENTREPRISE ? request.adresseEntreprise().trim() : null)
                .build();

        Client saved = clientRepository.save(client);
        return ClientCreateResponse.from(saved);
    }

    private String generateMatricule() {
        String maxMatricule = clientRepository.findMaxClientMatricule();
        long nextNumber = clientRepository.count() + 1;

        if (maxMatricule != null && maxMatricule.startsWith("CLT-")) {
            try {
                String numStr = maxMatricule.substring(4);
                nextNumber = Math.max(nextNumber, Long.parseLong(numStr) + 1);
            } catch (NumberFormatException ignored) {
            }
        }

        String matricule = String.format("CLT-%05d", nextNumber);
        while (userRepository.existsByMatricule(matricule)) {
            nextNumber++;
            matricule = String.format("CLT-%05d", nextNumber);
        }
        return matricule;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static void requireText(String value, String message) {
        if (!hasText(value)) throw new IllegalArgumentException(message);
    }


    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public Client updateClient(Long id, ClientUpdateRequest request) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));

        TypeClient resultingType = request.typeClient() != null ? request.typeClient()
                : client.getTypeClient() == null ? TypeClient.PARTICULIER : client.getTypeClient();
        if (resultingType == TypeClient.PARTICULIER && compteClientRepository.findByClientId(id).isPresent()) {
            throw new IllegalArgumentException("Un client ayant eu un compte financier reste une entreprise.");
        }
        String contactPhone = resultingType == TypeClient.ENTREPRISE && hasText(request.telephoneEntreprise())
                ? request.telephoneEntreprise().trim() : request.phone();
        String contactEmail = resultingType == TypeClient.ENTREPRISE && hasText(request.emailEntreprise())
                ? request.emailEntreprise().trim() : request.email();
        if (resultingType == TypeClient.ENTREPRISE) {
            String raisonSociale = hasText(request.raisonSociale()) ? request.raisonSociale() : client.getRaisonSociale();
            String numeroEntreprise = hasText(request.numeroEntreprise()) ? request.numeroEntreprise() : client.getNumeroEntreprise();
            String adresseEntreprise = hasText(request.adresseEntreprise()) ? request.adresseEntreprise() : client.getAdresseEntreprise();
            requireText(raisonSociale, "La raison sociale est obligatoire pour une entreprise.");
            requireText(numeroEntreprise, "Le NINEA est obligatoire pour une entreprise.");
            requireText(contactEmail != null ? contactEmail : client.getEmail(), "L'email de l'entreprise est obligatoire.");
            requireText(contactPhone != null ? contactPhone : client.getPhone(), "Le téléphone de l'entreprise est obligatoire.");
            requireText(adresseEntreprise, "L'adresse de l'entreprise est obligatoire.");
            client.setRaisonSociale(raisonSociale.trim());
            client.setNumeroEntreprise(numeroEntreprise.trim());
            client.setAdresseEntreprise(adresseEntreprise.trim());
            client.setEmailEntreprise(contactEmail != null ? contactEmail : client.getEmail());
        } else {
            client.setRaisonSociale(null);
            client.setNumeroEntreprise(null);
            client.setAdresseEntreprise(null);
            client.setEmailEntreprise(null);
        }
        client.setTypeClient(resultingType);
        if (contactPhone != null) client.setPhone(contactPhone);
        if (request.firstName() != null) client.setFirstName(request.firstName());
        if (request.lastName() != null) client.setLastName(request.lastName());
        if (contactEmail != null) client.setEmail(contactEmail);
        client.setUpdatedAt(java.time.LocalDateTime.now());

        return clientRepository.save(client);
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public void archiveClient(Long id) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));
        client.setEnabled(false);
        client.setUpdatedAt(java.time.LocalDateTime.now());
        clientRepository.save(client);
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public void unarchiveClient(Long id) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));
        client.setEnabled(true);
        client.setUpdatedAt(java.time.LocalDateTime.now());
        clientRepository.save(client);
    }

    @Transactional
    @Override
    /*@Caching(evict = {
            @CacheEvict(value = "dashboard_super_agent", allEntries = true),
            @CacheEvict(value = "dashboard_agent", allEntries = true)
    })*/
    public void deleteClient(Long id) {
        if (!clientRepository.existsById(id)) {
            throw new RuntimeException("Client non trouvé");
        }
        clientRepository.deleteById(id);
    }

    @Transactional
    @Override
    public void anonymizeClient(Long id) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));

        client.setFirstName("[Anonymisé]");
        client.setLastName("[Anonymisé]");
        client.setEmail("anonyme-" + id + "@supprime.local");
        client.setPhone("0000000000");
        client.setUsername("anonyme-" + id);
        client.setPassword(passwordEncoder.encode(java.util.UUID.randomUUID().toString()));
        client.setEnabled(false);
        client.setUpdatedAt(java.time.LocalDateTime.now());

        clientRepository.save(client);
    }

    @Override
    public List<Client> searchClients(String keyword) {
        return clientRepository.searchClients(keyword);
    }

    @Override
    public Page<Client> searchClients(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(
                Sort.Order.desc("updatedAt").nullsLast(),
                Sort.Order.desc("createdAt").nullsLast(),
                Sort.Order.desc("id")
        ));
        return clientRepository.searchClients(keyword, pageable);
    }

    @Override
    public Page<Client> getArchivedClients(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(
                Sort.Order.desc("updatedAt").nullsLast(),
                Sort.Order.desc("createdAt").nullsLast(),
                Sort.Order.desc("id")
        ));
        return clientRepository.findByEnabled(false, pageable);
    }

    @Override
    public List<Client> getRecentClients() {

        return clientRepository.findTop5ByOrderByCreatedAtDesc();
    }

    @Override
    public Client getClientConnecte() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        User user = userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new RuntimeException("Utilisateur connecté introuvable"));
        if (!(user instanceof Client client)) {
            throw new IllegalStateException("Cette opération requiert un compte Client");
        }
        return client;
    }

    @Transactional
    public void updateClientFideleConfig(Long id, ClientFideleRequest request) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Client non trouvé"));

        client.setClientFidele(true);

        // On ne met à jour que les champs qui ont été envoyés (non null)
        if (request.echeance() != null) {
            client.setEcheance(request.echeance());
        }
        if (request.montantPlafondEcheance() != null) {
            if (request.montantPlafondEcheance().signum() < 0) throw new IllegalArgumentException("Le plafond d'encours impayé ne peut pas être négatif.");
            client.setMontantPlafondEcheance(request.montantPlafondEcheance());
        }
        if (request.ninea() != null) {
            client.setNinea(request.ninea());
        }
        if (request.rccm() != null) {
            client.setRccm(request.rccm());
        }
        if (request.rib() != null) {
            client.setRib(request.rib());
        }

        client.setUpdatedAt(java.time.LocalDateTime.now());
        clientRepository.save(client);
    }

    @Override
    @Transactional
    public Client configurerRemise(Long id, Integer montantRemise) {
        if (montantRemise == null || montantRemise < 0 || montantRemise > 100) {
            throw new IllegalArgumentException("La remise doit être comprise entre 0 et 100 %.");
        }
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Client non trouvé"));
        client.setMontantRemise(montantRemise);
        client.setUpdatedAt(java.time.LocalDateTime.now());
        return clientRepository.save(client);
    }

    @Override
    @Transactional
    public void removeClientFidele(Long id) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Client non trouvé"));
        client.setClientFidele(false);
        compteClientRepository.findByClientId(id).ifPresent(compte -> compte.setActif(false));
        client.setUpdatedAt(java.time.LocalDateTime.now());
        clientRepository.save(client);
    }

    @Override
    @Transactional
    public Client updateConditionsFinancieres(Long id, sn.oas.facturation.features.client.dto.ConditionsFinancieresRequest request) {
        if (request == null) throw new IllegalArgumentException("Les conditions financières sont obligatoires.");
        if (request.echeanceJours() != null && (request.echeanceJours() < 1 || request.echeanceJours() > 3650))
            throw new IllegalArgumentException("L'échéance doit être comprise entre 1 et 3650 jours.");
        if (request.plafondPeriode() != null && request.plafondPeriode().signum() < 0)
            throw new IllegalArgumentException("Le plafond d'encours impayé ne peut pas être négatif.");
        if (request.plafondPeriode() != null && (request.echeanceJours() == null || request.echeanceJours() <= 0))
            throw new IllegalArgumentException("Un délai de paiement est obligatoire pour définir un plafond d'encours.");
        Client client = clientRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Client non trouvé"));
        client.setEcheance(request.echeanceJours());
        client.setMontantPlafondEcheance(request.plafondPeriode());
        client.setUpdatedAt(java.time.LocalDateTime.now());
        return clientRepository.save(client);
    }

    /*
    @Override
    public void toggleClientFidele(Long id) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));
        client.setClientFidele(!client.isClientFidele());
        clientRepository.save(client);
    }



    @Override
    public void updateClientFidele(Long id, ClientFideleRequest request) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));
        client.setClientFidele(request.isClientFidele());
        clientRepository.save(client);
    }

    @Override
    public void updateClientNinea(Long id, ClientFideleRequest request) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));
        client.setNinea(request.ninea());
        clientRepository.save(client);
    }

    @Override
    public void updateClientRccm(Long id, ClientFideleRequest request) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));
        client.setRccm(request.rccm());
        clientRepository.save(client);
    }

    @Override
    public void updateClientRib(Long id, ClientFideleRequest request) {
        Client client = clientRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Client non trouvé"));
        client.setRib(request.rib());
        clientRepository.save(client);
    }
        */
}
