
package sn.oas.facturation.shared.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.view.RedirectView;

@RestController
@Tag(name = "Accueil", description = "Redirection et statut de l'API")
public class HomeController {

    @Value("${server.port:9090}")
    private String serverPort;

    @Value("${springdoc.swagger-ui.enabled:true}")
    private boolean swaggerUiEnabled;

    @GetMapping("/")
    @Operation(summary = "Ouvrir la documentation ou vérifier le statut de l’API")
    public RedirectView redirectToSwagger() {
        return new RedirectView(swaggerUiEnabled ? "/swagger-ui/index.html" : "/actuator/health");
    }

    @GetMapping("/status")
    @Operation(summary = "Vérifier le statut de l'API")
    public String status() {
        return "API Facturation is running on port " + serverPort;
    }
}
