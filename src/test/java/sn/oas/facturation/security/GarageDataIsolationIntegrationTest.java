package sn.oas.facturation.security;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.data.enums.TypeClient;
import sn.oas.facturation.features.client.repository.ClientRepository;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.ordreReparation.data.entity.OrdreReparation;
import sn.oas.facturation.features.ordreReparation.data.enums.StatutOrdreReparation;
import sn.oas.facturation.features.ordreReparation.repository.OrdreReparationRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;
import sn.oas.facturation.features.vehicule.repository.VehiculeRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class GarageDataIsolationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private GarageRepository garageRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private VehiculeRepository vehiculeRepository;

    @Autowired
    private OrdreReparationRepository ordreReparationRepository;

    @Test
    void agentCannotReadAnotherGaragesRepairByIdOrOverrideItsGarageHeader() throws Exception {
        Garage garageA = garageRepository.save(garage("Garage A", "GA001"));
        Garage garageB = garageRepository.save(garage("Garage B", "GB001"));
        Client client = clientRepository.save(client());
        Vehicule vehicule = vehiculeRepository.save(Vehicule.builder()
                .immatriculation("DK-TEST-01")
                .marque("Test")
                .modele("Isolation")
                .kilometrage(12000d)
                .client(client)
                .build());
        OrdreReparation ordre = ordreReparationRepository.saveAndFlush(OrdreReparation.builder()
                .numero("OR-TEST-GARAGE-B")
                .garage(garageB)
                .client(client)
                .vehicule(vehicule)
                .statut(StatutOrdreReparation.RECEPTION)
                .descriptionTravaux("Dossier confidentiel du garage B")
                .build());

        assertNotNull(ordre.getId());
        Agent agentGarageB = agent(garageB);
        Agent agentGarageA = agent(garageA);

        mockMvc.perform(get("/api/ordres-reparation/{id}", ordre.getId())
                        .with(user(agentGarageB))
                        .header("X-Garage-ID", garageB.getId()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/ordres-reparation/{id}", ordre.getId())
                        .with(user(agentGarageA))
                        .header("X-Garage-ID", garageB.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Dossier confidentiel du garage B"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("OR-TEST-GARAGE-B"))));
    }

    private static Garage garage(String name, String prefix) {
        return Garage.builder().nom(name).localite("Dakar").prefixe(prefix).build();
    }

    private static Client client() {
        return Client.builder()
                .matricule("CLT-ISOLATION-1")
                .username("isolation@test.sn")
                .phone("770000001")
                .email("isolation@test.sn")
                .firstName("Client")
                .lastName("Isolation")
                .password("unused-test-password")
                .typeClient(TypeClient.PARTICULIER)
                .build();
    }

    private static Agent agent(Garage garage) {
        return Agent.builder()
                .username("agent-" + garage.getPrefixe() + "@test.sn")
                .role(Role.AGENT)
                .garage(garage)
                .build();
    }
}
