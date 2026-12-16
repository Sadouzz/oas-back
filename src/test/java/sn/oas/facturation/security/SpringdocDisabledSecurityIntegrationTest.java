package sn.oas.facturation.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.security.api-docs-public=false",
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false"
})
class SpringdocDisabledSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void disabledDocumentationIsNotAccessibleThroughSpringSecurity() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().is4xxClientError());
    }

    @Test
    void apiRootFallsBackToHealthCheckWhenSwaggerIsDisabled() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/actuator/health"));
    }
}
