package sn.oas.facturation.features.marketplace;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.data.enums.TypeClient;
import sn.oas.facturation.features.client.repository.ClientRepository;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.marketplace.data.entity.DemandeProduit;
import sn.oas.facturation.features.marketplace.data.entity.Produit;
import sn.oas.facturation.features.marketplace.data.enums.StatutDemandeProduit;
import sn.oas.facturation.features.marketplace.repository.DemandeProduitRepository;
import sn.oas.facturation.features.marketplace.repository.ProduitRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.GaragePermission;
import sn.oas.facturation.features.user.data.enums.Role;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MarketplaceAccessIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping;
    @Autowired GarageRepository garageRepository;
    @Autowired ClientRepository clientRepository;
    @Autowired ProduitRepository produitRepository;
    @Autowired DemandeProduitRepository demandeProduitRepository;

    private Client clientA;
    private Client clientB;
    private Agent agent;
    private Produit availableProduct;

    @BeforeEach
    void setUp() {
        Garage garage = garageRepository.save(Garage.builder().nom("Garage marketplace")
                .localite("Dakar").prefixe("MKT01").build());
        clientA = clientRepository.save(client("market-a@test.sn", "CL-MKT-A", "770000001"));
        clientB = clientRepository.save(client("market-b@test.sn", "CL-MKT-B", "770000002"));
        agent = Agent.builder().username("market-agent@test.sn").role(Role.AGENT).garage(garage).build();
        agent.getPermissionOverrides().put(GaragePermission.MARKETPLACE_PRODUCTS_MANAGE, true);
        agent.getPermissionOverrides().put(GaragePermission.MARKETPLACE_REQUEST_READ, true);

        availableProduct = produitRepository.save(Produit.builder().nom("Filtre disponible")
                .description("Pièce visible au client").prix(12000.0).disponible(true).archive(false).build());
        produitRepository.save(Produit.builder().nom("Filtre indisponible")
                .description("Ne doit pas sortir au catalogue").prix(10000.0).disponible(false).archive(false).build());
        produitRepository.save(Produit.builder().nom("Filtre archivé")
                .description("Ne doit pas sortir au catalogue").prix(8000.0).disponible(true).archive(true).build());
    }

    @Test
    void cataloguePublicNExposeQueLesProduitsDisponiblesEtNonArchives() throws Exception {
        mockMvc.perform(get("/api/marketplace/produits"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].nom").value("Filtre disponible"));

        mockMvc.perform(get("/api/marketplace/produits/archives"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/marketplace/produits/archives")
                        .with(user(clientA.getUsername()).roles("CLIENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/marketplace/produits/archives").with(user(agent)))
                .andExpect(status().isOk());
    }

    @Test
    void creationDeDemandeEstReserveeAuClientConnecte() throws Exception {
        String demande = """
                {"produitId":%d,"quantite":2,"message":"Livraison souhaitée"}
                """.formatted(availableProduct.getId());

        mockMvc.perform(post("/api/marketplace/demandes")
                        .contentType(MediaType.APPLICATION_JSON).content(demande))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/marketplace/demandes").with(user(agent)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(demande))
                .andExpect(status().isForbidden());
    }

    @Test
    void unClientNePeutPasAnnulerLaDemandeDUnAutreClient() throws Exception {
        DemandeProduit demande = demandeProduitRepository.save(DemandeProduit.builder()
                .numero("DMD-MKT-1").client(clientA).produit(availableProduct)
                .quantite(1).statut(StatutDemandeProduit.EN_ATTENTE).build());

        mockMvc.perform(patch("/api/marketplace/demandes/{id}/annuler", demande.getId())
                        .with(user(clientB.getUsername()).roles("CLIENT")).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("introuvable")));

        assertEquals(StatutDemandeProduit.EN_ATTENTE,
                demandeProduitRepository.findById(demande.getId()).orElseThrow().getStatut());
        mockMvc.perform(get("/api/marketplace/demandes/mes-demandes")
                        .with(user(clientA.getUsername()).roles("CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));
    }

    @Test
    void lesRoutesDacceptationSontEnregistreesSansMappingAmbigu() {
        var registeredPaths = handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream())
                .collect(java.util.stream.Collectors.toSet());

        org.junit.jupiter.api.Assertions.assertTrue(registeredPaths.contains("/api/marketplace/{id}/valider"));
        org.junit.jupiter.api.Assertions.assertTrue(registeredPaths.contains("/api/marketplace/demandes/{id}/accepter"));
    }

    private Client client(String username, String matricule, String phone) {
        return Client.builder().username(username).email(username).phone(phone)
                .matricule(matricule).firstName("Client").lastName("Marketplace")
                .password("unused-test-password").typeClient(TypeClient.PARTICULIER).build();
    }
}
