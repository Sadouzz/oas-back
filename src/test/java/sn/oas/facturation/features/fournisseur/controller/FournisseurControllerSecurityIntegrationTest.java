package sn.oas.facturation.features.fournisseur.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import sn.oas.facturation.features.fournisseur.service.FournisseurService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FournisseurControllerSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FournisseurService fournisseurService;

    @BeforeEach
    void setUp() {
        when(fournisseurService.getAllFournisseur(0, 10)).thenReturn(Page.empty());
    }

    @Test
    void anonymousUsersCannotReadOrMutateSuppliers() throws Exception {
        mockMvc.perform(get("/api/fournisseurs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/fournisseurs/1")).andExpect(status().isUnauthorized());

        for (var request : mutations()) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(fournisseurService);
    }

    @Test
    void clientsAndTechniciansCannotReadInternalSuppliers() throws Exception {
        for (String role : List.of("CLIENT", "TECHNICIEN")) {
            mockMvc.perform(get("/api/fournisseurs").with(user("user@test.sn").roles(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/fournisseurs/1").with(user("user@test.sn").roles(role)))
                    .andExpect(status().isForbidden());
            for (var request : mutations()) {
                mockMvc.perform(request.with(user("user@test.sn").roles(role)))
                        .andExpect(status().isForbidden());
            }
        }
        verifyNoInteractions(fournisseurService);
    }

    @Test
    void garageRolesWithSupplierReadPermissionCanRead() throws Exception {
        for (String role : List.of("SUPER_AGENT", "MASTER", "AGENT", "CHEF_ATELIER", "AGENT_MAGASIN")) {
            mockMvc.perform(get("/api/fournisseurs").with(user("staff@test.sn").roles(role)))
                    .andExpect(status().isOk());
        }
    }

    private List<org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder> mutations() {
        String body = "{\"numero\":\"FO-TEST\",\"nom\":\"Fournisseur test\"}";
        return List.of(
                post("/api/fournisseurs").contentType(MediaType.APPLICATION_JSON).content(body),
                post("/api/fournisseurs/create").contentType(MediaType.APPLICATION_JSON).content(body),
                put("/api/fournisseurs/1").contentType(MediaType.APPLICATION_JSON).content(body),
                delete("/api/fournisseurs/1"),
                patch("/api/fournisseurs/1/archive"),
                patch("/api/fournisseurs/1/unarchive"));
    }
}
