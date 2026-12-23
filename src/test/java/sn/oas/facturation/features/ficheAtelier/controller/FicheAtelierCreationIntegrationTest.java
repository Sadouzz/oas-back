package sn.oas.facturation.features.ficheAtelier.controller;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FicheAtelierCreationIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired EntityManager entityManager;
    // La numérotation utilise un upsert PostgreSQL que H2 ne prend pas en charge.
    @MockitoBean DocumentNumberGeneratorService documentNumberGeneratorService;

    private Agent agent;
    private Client client;
    private Vehicule vehicule;

    @BeforeEach
    void setUp() {
        Garage garage = Garage.builder().nom("Garage test").localite("Dakar").prefixe("FAT01").build();
        entityManager.persist(garage);
        client = Client.builder().username("client.fiche@test.sn").email("client.fiche@test.sn")
                .matricule("CLI-FAT-01").password("x").firstName("Awa").lastName("Diop").phone("+221770000001").build();
        entityManager.persist(client);
        vehicule = Vehicule.builder().immatriculation("DK-FAT-01").marque("BMW").modele("X5")
                .kilometrage(50_000d).client(client).build();
        entityManager.persist(vehicule);
        entityManager.flush();
        agent = Agent.builder().username("agent.fiche@test.sn").role(Role.AGENT).garage(garage).build();
        when(documentNumberGeneratorService.getCurrentGarage()).thenReturn(garage);
        when(documentNumberGeneratorService.generateNextNumber(any(), any())).thenReturn("FAT01-FA-2026-0001");
    }

    @Test
    void laFicheCreeeMetAJourLeKilometrageDuVehicule() throws Exception {
        creer("Moussa Fall", "+221770000000", "62000")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.kilometrage").value(62000));

        entityManager.flush();
        entityManager.clear();
        assertEquals(62_000d, entityManager.find(Vehicule.class, vehicule.getId()).getKilometrage());
    }

    @Test
    void unChampObligatoireManquantRenvoieUneErreurLisible() throws Exception {
        creer("", "+221770000000", "62000").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Le nom du chauffeur est obligatoire."));
        creer("Moussa Fall", "", "62000").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Le numéro de téléphone du chauffeur est obligatoire."));
        creer("Moussa Fall", "+221770000000", "null").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Le kilométrage est obligatoire et doit être supérieur à 0."));
    }

    private ResultActions creer(String nom, String telephone, String kilometrage) throws Exception {
        return mockMvc.perform(post("/api/fiches-atelier").with(user(agent))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"clientId": %d, "vehiculeId": %d, "nomChauffeur": "%s", "telephoneChauffeur": "%s",
                         "kilometrage": %s, "niveauEssence": 50, "designationTravaux": "Vidange",
                         "lignesReception": [{"nom": "Radio", "etat": true}],
                         "lignesDefauts": [{"nom": "Capot", "present": false, "designation": ""}],
                         "signatureReceptionnaireBase64": "data:image/png;base64,AAAA",
                         "signatureBase64": "data:image/png;base64,AAAA", "conditionsAcceptees": true}
                        """.formatted(client.getId(), vehicule.getId(), nom, telephone, kilometrage)));
    }
}
