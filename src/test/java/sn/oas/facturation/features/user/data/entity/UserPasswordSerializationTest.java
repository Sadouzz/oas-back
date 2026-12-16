package sn.oas.facturation.features.user.data.entity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.vehicule.data.entity.Vehicule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class UserPasswordSerializationTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void passwordHashIsNotSerializedOnAUserResponse() throws Exception {
        User user = new User();
        user.setUsername("user@example.sn");
        user.setPassword("$2a$10$encoded-hash");

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(user));

        assertFalse(json.has("password"));
        assertEquals("$2a$10$encoded-hash", user.getPassword());
    }

    @Test
    void passwordHashIsNotSerializedForInheritedAndNestedUserEntities() throws Exception {
        Client client = new Client();
        client.setUsername("client@example.sn");
        client.setPassword("$2a$10$client-hash");

        Vehicule vehicule = Vehicule.builder()
                .immatriculation("DK-000-AA")
                .modele("Test")
                .marque("OAS")
                .kilometrage(0d)
                .client(client)
                .build();
        JsonNode vehicleJson = objectMapper.readTree(objectMapper.writeValueAsString(vehicule));

        Technicien technicien = new Technicien();
        technicien.setUsername("technicien@example.sn");
        technicien.setPassword("$2a$10$technician-hash");
        JsonNode technicianJson = objectMapper.readTree(objectMapper.writeValueAsString(technicien));

        assertFalse(vehicleJson.path("client").has("password"));
        assertFalse(technicianJson.has("password"));
    }

    @Test
    void writeOnlyPasswordCanStillBeDeserializedForServerSideFlows() throws Exception {
        User user = objectMapper.readValue("{\"password\":\"encoded-on-server\"}", User.class);

        assertEquals("encoded-on-server", user.getPassword());
    }
}
