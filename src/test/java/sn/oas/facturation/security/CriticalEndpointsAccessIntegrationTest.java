package sn.oas.facturation.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CriticalEndpointsAccessIntegrationTest {

    private static final List<String> STAFF_ENDPOINTS = List.of(
            "/api/factures/1",
            "/api/notes-prix/1",
            "/api/recus/en-cours",
            "/api/ordres-reparation/1");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void anonymousCannotReadFinancialOrRepairRecords() throws Exception {
        for (String endpoint : STAFF_ENDPOINTS) {
            mockMvc.perform(get(endpoint)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void clientAndTechnicianCannotReadStaffFinancialOrRepairRecords() throws Exception {
        for (String role : List.of("CLIENT", "TECHNICIEN")) {
            for (String endpoint : STAFF_ENDPOINTS) {
                mockMvc.perform(get(endpoint).with(user("restricted@test.sn").roles(role)))
                        .andExpect(status().isForbidden());
            }
        }
    }
}
