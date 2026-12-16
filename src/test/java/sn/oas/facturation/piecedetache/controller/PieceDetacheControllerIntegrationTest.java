package sn.oas.facturation.piecedetache.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.features.user.data.enums.GaragePermission;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PieceDetacheControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private GarageRepository garageRepository;

    private Agent magasinier;
    private Agent agent;
    private Agent chefAtelier;

    @BeforeEach
    void setUpGarageUsers() {
        Garage garage = garageRepository.save(Garage.builder()
                .nom("Garage test")
                .localite("Dakar")
                .prefixe("TST01")
                .build());
        magasinier = testAgent("magasin@test.sn", Role.AGENT_MAGASIN, garage);
        agent = testAgent("agent@test.sn", Role.AGENT, garage);
        chefAtelier = testAgent("atelier@test.sn", Role.CHEF_ATELIER, garage);
    }

    private Agent testAgent(String username, Role role, Garage garage) {
        return Agent.builder().username(username).role(role).garage(garage).build();
    }

    @Test
    void createPdp_returnsOk() throws Exception {
        mockMvc.perform(post("/api/pieces-detachees/create")
                        .with(user(magasinier))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "PDP",
                                  "designation": "SN-PDP-TEST-001",
                                  "reference": "REF-PDP-001",
                                  "categorie": "Freinage",
                                  "pourcentage": 12.5,
                                  "statut": "ACTIF",
                                  "stockMagasin": 50,
                                  "prixUnitaire": 2500.0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.designation").value("SN-PDP-TEST-001"))
                .andExpect(jsonPath("$.data.qteReelle").value(50))
                .andExpect(jsonPath("$.data.stockAtelier").value(0))
                .andExpect(jsonPath("$.data.type").value("PDP"));
    }

    @Test
    void listFilterByType_returnsOnlyMatchingType() throws Exception {
        createPdgViaApi("SN-PDG-FILTER", "REF-F1", "Moteur");
        createPdgViaApi("SN-PDS-FILTER", "REF-F2", "Carrosserie");

        mockMvc.perform(get("/api/pieces-detachees")
                        .with(user(agent))
                        .param("type", "PDG"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.data.content[*].type", everyItem(is("PDG"))));
    }

    @Test
    void searchByKeyword_findsByDesignation() throws Exception {
        createPdgViaApi("SN-SEARCH-001", "REF-S1", "Transmission");

        mockMvc.perform(get("/api/pieces-detachees")
                        .with(user(agent))
                        .param("keyword", "SEARCH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].designation", hasItem(containsStringIgnoringCase("SEARCH"))));
    }

    @Test
    void createWithoutAuth_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/pieces-detachees/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "PDG",
                                  "designation": "SN-NO-AUTH",
                                  "reference": "REF-NA",
                                  "categorie": "Test",
                                  "pourcentage": 1.0,
                                  "statut": "ACTIF"
                                }
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void chefAtelierCanReadButCannotCreateParts() throws Exception {
        mockMvc.perform(get("/api/pieces-detachees")
                        .with(user(chefAtelier)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/pieces-detachees/create")
                        .with(user(chefAtelier))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"PDP","designation":"Pièce test","reference":"PDP-TEST"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void individualProformaGrantIsCheckedByTheHttpEndpoint() throws Exception {
        var garage = new sn.oas.facturation.features.garage.data.entity.Garage();
        garage.setId(Long.MAX_VALUE);
        Agent granted = Agent.builder().username("magasinier-autorise").role(Role.AGENT_MAGASIN).garage(garage).build();
        granted.getPermissionOverrides().put(GaragePermission.PROFORMA_READ, true);
        granted.getPermissionOverrides().put(GaragePermission.PROFORMA_CREATE, true);

        mockMvc.perform(get("/api/proformas").with(user(granted)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/proformas").with(user("magasinier-standard").roles("AGENT_MAGASIN")))
                .andExpect(status().isForbidden());

        String document = """
                {"clientId":9223372036854775807,"kilometrage":0}
                """;
        mockMvc.perform(post("/api/proformas").with(user(granted))
                        .contentType(MediaType.APPLICATION_JSON).content(document))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.message", containsString("Client non trouvé")));

        mockMvc.perform(post("/api/proformas").with(user("magasinier-standard").roles("AGENT_MAGASIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(document))
                .andExpect(status().isForbidden());
    }

    private void createPdgViaApi(String numeroSerie, String reference, String categorie) throws Exception {
        mockMvc.perform(post("/api/pieces-detachees/create")
                        .with(user(magasinier))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "PDG",
                                  "designation": "%s",
                                  "reference": "%s",
                                  "categorie": "%s",
                                  "pourcentage": 8.0,
                                  "statut": "ACTIF"
                                }
                                """.formatted(numeroSerie, reference, categorie)))
                .andExpect(status().isOk());
    }
}
