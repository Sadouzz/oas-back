package sn.oas.facturation.features.notification.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.oas.facturation.features.notification.data.entity.ClientEmailTemplateConfig;
import sn.oas.facturation.features.notification.repository.ClientEmailTemplateConfigRepository;

/**
 * Initialise en base les modèles de messages email clients par défaut s'ils sont absents.
 * Ne modifie jamais les modèles déjà personnalisés.
 */
@Component
@RequiredArgsConstructor
public class ClientEmailTemplateInitializer implements ApplicationRunner {

    private final ClientEmailTemplateConfigRepository repository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (ClientEmailTemplateConfig def : ClientEmailTemplateDefaults.all().values()) {
            if (!repository.existsById(def.getCode())) {
                repository.save(ClientEmailTemplateDefaults.getDefault(def.getCode()));
            }
        }
    }
}
