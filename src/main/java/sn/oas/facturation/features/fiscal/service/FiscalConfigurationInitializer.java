package sn.oas.facturation.features.fiscal.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Garantit la présence de la configuration fiscale (TVA 18 %, timbre 1 %) dès le démarrage,
 * notamment juste après une réinitialisation de la base.
 */
@Component
@Order(0)
@RequiredArgsConstructor
public class FiscalConfigurationInitializer implements ApplicationRunner {

    private final FiscalConfigurationService fiscalConfigurationService;

    @Override
    public void run(ApplicationArguments args) {
        fiscalConfigurationService.getCurrent();
    }
}
