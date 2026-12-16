package sn.oas.facturation.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "management.endpoints.web.exposure.include=health,info,prometheus,metrics",
        "management.endpoint.health.show-details=when-authorized",
        "management.endpoint.health.roles=SUPER_AGENT,MASTER"
})
class ActuatorSecurityIntegrationTest {

    private static final List<String> OPERATIONAL_ENDPOINTS = List.of(
            "/actuator/info",
            "/actuator/metrics",
            "/actuator/prometheus");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void publicHealthCheckReturnsStatusWithoutComponentDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").exists())
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void operationalEndpointsRejectAnonymousAndClientUsers() throws Exception {
        for (String endpoint : OPERATIONAL_ENDPOINTS) {
            mockMvc.perform(get(endpoint)).andExpect(status().is4xxClientError());
            mockMvc.perform(get(endpoint).with(user("client@test.sn").roles("CLIENT")))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/actuator/health").with(user("client@test.sn").roles("CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void superAgentAndMasterCanUseOperationalEndpoints() throws Exception {
        for (String role : List.of("SUPER_AGENT", "MASTER")) {
            for (String endpoint : OPERATIONAL_ENDPOINTS) {
                mockMvc.perform(get(endpoint).with(user("ops@test.sn").roles(role)))
                        .andExpect(status().isOk());
            }
        }
    }
}
