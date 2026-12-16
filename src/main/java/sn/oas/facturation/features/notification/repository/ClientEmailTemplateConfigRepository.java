package sn.oas.facturation.features.notification.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import sn.oas.facturation.features.notification.data.entity.ClientEmailTemplateConfig;

import java.util.List;

@Repository
public interface ClientEmailTemplateConfigRepository extends JpaRepository<ClientEmailTemplateConfig, String> {

    List<ClientEmailTemplateConfig> findAllByOrderByCodeAsc();
}
