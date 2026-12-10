package sn.oas.facturation.features.garage.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.service.GarageService;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GarageControllerSecurityIntegrationTest {

    private static final String REQUEST_BODY = """
            {"nom":"Garage test","localite":"Dakar","prefixe":"TST","numeroFixe":null,"numeroWhatsapp":null,"email":"garage@test.sn"}
            """;

    private static final List<Mutation> MUTATIONS = List.of(
            new Mutation(HttpMethod.POST, "/api/admin/garages"),
            new Mutation(HttpMethod.PUT, "/api/admin/garages/1"),
            new Mutation(HttpMethod.DELETE, "/api/admin/garages/1"),
            new Mutation(HttpMethod.POST, "/api/admin/garages/1/restore"));

    private static final List<String> READS = List.of(
            "/api/admin/garages",
            "/api/admin/garages/1");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GarageService garageService;

    @BeforeEach
    void setUp() {
        Garage garage = Garage.builder()
                .nom("Garage test")
                .localite("Dakar")
                .prefixe("TST")
                .email("garage@test.sn")
                .archived(false)
                .build();
        garage.setId(1L);

        when(garageService.createGarage(any())).thenReturn(garage);
        when(garageService.updateGarage(anyLong(), any())).thenReturn(garage);
        when(garageService.getGarageById(1L)).thenReturn(garage);
        when(garageService.getAllGarages(false, 0, 10)).thenReturn(org.springframework.data.domain.Page.empty());
    }

    @Test
    void anonymousUsersCannotReadOrMutateGarageAdministration() throws Exception {
        for (String path : READS) {
            mockMvc.perform(get(path)).andExpect(status().is4xxClientError());
        }
        for (Mutation mutation : MUTATIONS) {
            mockMvc.perform(mutationRequest(mutation)).andExpect(status().is4xxClientError());
        }
    }

    @Test
    void clientsCannotReadOrMutateGarageAdministrationOrGenericAdminRoutes() throws Exception {
        for (String path : READS) {
            mockMvc.perform(get(path).with(user("client@test.sn").roles("CLIENT")))
                    .andExpect(status().isForbidden());
        }
        for (Mutation mutation : MUTATIONS) {
            mockMvc.perform(mutationRequest(mutation).with(user("client@test.sn").roles("CLIENT")))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/admin/unmapped").with(user("client@test.sn").roles("CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlySuperAgentCanUseGarageAdministration() throws Exception {
        for (String path : READS) {
            mockMvc.perform(get(path).with(user("super@test.sn").roles("SUPER_AGENT")))
                    .andExpect(status().isOk());
        }
        for (Mutation mutation : MUTATIONS) {
            int expectedStatus = mutation.method() == HttpMethod.DELETE
                    ? 204
                    : mutation.method() == HttpMethod.POST && !mutation.path().endsWith("/restore") ? 201 : 200;
            mockMvc.perform(mutationRequest(mutation).with(user("super@test.sn").roles("SUPER_AGENT")))
                    .andExpect(status().is(expectedStatus));
        }
    }

    @Test
    void otherStaffRolesCannotManageTheGlobalGarageDirectory() throws Exception {
        for (String role : List.of("MASTER", "AGENT", "CHEF_ATELIER", "AGENT_MAGASIN")) {
            for (String path : READS) {
                mockMvc.perform(get(path).with(user("staff@test.sn").roles(role)))
                        .andExpect(status().isForbidden());
            }
            for (Mutation mutation : MUTATIONS) {
                mockMvc.perform(mutationRequest(mutation).with(user("staff@test.sn").roles(role)))
                        .andExpect(status().isForbidden());
            }
        }
    }

    private MockHttpServletRequestBuilder mutationRequest(Mutation mutation) {
        MockHttpServletRequestBuilder request = request(mutation.method(), mutation.path());
        if (mutation.method() == HttpMethod.POST || mutation.method() == HttpMethod.PUT) {
            request.contentType(MediaType.APPLICATION_JSON).content(REQUEST_BODY);
        }
        return request;
    }

    private record Mutation(HttpMethod method, String path) {}
}
