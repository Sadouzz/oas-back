package sn.oas.facturation.features.partenaire.controller;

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
import sn.oas.facturation.features.partenaire.data.entity.Partenaire;
import sn.oas.facturation.features.partenaire.service.PartenaireService;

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
class PartenaireControllerSecurityIntegrationTest {

    private static final String REQUEST_BODY = """
            {"nom":"Partenaire test","description":"Test de sécurité","logo":"logo.png","type":"LOCAL"}
            """;

    private static final List<Mutation> MUTATIONS = List.of(
            new Mutation(HttpMethod.POST, "/api/partenaires"),
            new Mutation(HttpMethod.POST, "/api/partenaires/create"),
            new Mutation(HttpMethod.PUT, "/api/partenaires/1"),
            new Mutation(HttpMethod.DELETE, "/api/partenaires/1"),
            new Mutation(HttpMethod.PATCH, "/api/partenaires/1/archive"),
            new Mutation(HttpMethod.PATCH, "/api/partenaires/1/unarchive"));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PartenaireService partenaireService;

    @BeforeEach
    void setUp() {
        Partenaire partenaire = Partenaire.builder().nom("Partenaire test").description("Test de sécurité").build();
        when(partenaireService.getAllPartenaires(0, 10)).thenReturn(org.springframework.data.domain.Page.empty());
        when(partenaireService.getPartenaireById(1L)).thenReturn(partenaire);
        when(partenaireService.createPartenaire(any())).thenReturn(partenaire);
        when(partenaireService.updatePartenaire(anyLong(), any())).thenReturn(partenaire);
        when(partenaireService.archivePartenaire(anyLong())).thenReturn(partenaire);
        when(partenaireService.unarchivePartenaire(anyLong())).thenReturn(partenaire);
    }

    @Test
    void publicReadRoutesRemainAvailableWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/partenaires")).andExpect(status().isOk());
        mockMvc.perform(get("/api/partenaires/1")).andExpect(status().isOk());
    }

    @Test
    void anonymousRequestsCannotUseAnyMutationRoute() throws Exception {
        for (Mutation mutation : MUTATIONS) {
            mockMvc.perform(mutationRequest(mutation))
                    .andExpect(status().is4xxClientError());
        }
    }

    @Test
    void clientAndRegularGarageRolesCannotUseAnyMutationRoute() throws Exception {
        for (String role : List.of("CLIENT", "AGENT", "CHEF_ATELIER", "AGENT_MAGASIN")) {
            for (Mutation mutation : MUTATIONS) {
                mockMvc.perform(mutationRequest(mutation).with(user("user@test.sn").roles(role)))
                        .andExpect(status().isForbidden());
            }
        }
    }

    @Test
    void onlySuperAgentAndMasterCanUseAnyMutationRoute() throws Exception {
        for (String role : List.of("SUPER_AGENT", "MASTER")) {
            for (Mutation mutation : MUTATIONS) {
                int expectedStatus = mutation.method() == HttpMethod.DELETE ? 204 : 200;
                mockMvc.perform(mutationRequest(mutation).with(user("admin@test.sn").roles(role)))
                        .andExpect(status().is(expectedStatus));
            }
        }
    }

    private MockHttpServletRequestBuilder mutationRequest(Mutation mutation) {
        MockHttpServletRequestBuilder request = request(mutation.method(), mutation.path());
        if (mutation.method() != HttpMethod.DELETE) {
            request.contentType(MediaType.APPLICATION_JSON).content(REQUEST_BODY);
        }
        return request;
    }

    private record Mutation(HttpMethod method, String path) {}
}
