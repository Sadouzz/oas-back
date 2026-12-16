package sn.oas.facturation.shared.tenant;

import jakarta.persistence.PrePersist;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;

public class TenantListener {

    @PrePersist
    public void setGarage(Object entity) {
        if (entity instanceof TenantAware tenantAware) {
            if (tenantAware.getGarage() == null) {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth != null && auth.getPrincipal() instanceof Agent agent) {
                    if (agent.getRole() == Role.SUPER_AGENT) {
                        tenantAware.setGarage(resolveSelectedGarage());
                    } else {
                        tenantAware.setGarage(requireGarage(agent.getGarage(), "Votre compte n’est rattaché à aucun garage."));
                    }
                } else if (auth != null && auth.getPrincipal() instanceof Technicien technicien) {
                    tenantAware.setGarage(requireGarage(technicien.getGarage(), "Votre compte technicien n’est rattaché à aucun garage."));
                }
            }
        }
    }

    private Garage resolveSelectedGarage() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            throw new AccessDeniedException("Un garage doit être sélectionné pour cette opération.");
        }
        String value = attributes.getRequest().getHeader("X-Garage-ID");
        if (value == null || value.isBlank()) {
            throw new AccessDeniedException("Un garage doit être sélectionné pour cette opération.");
        }
        long id = GarageContextPolicy.parseSelectedGarageId(value);
        Garage garage = new Garage();
        garage.setId(id);
        return garage;
    }

    private Garage requireGarage(Garage garage, String message) {
        if (garage == null || garage.getId() == null || garage.getId() <= 0) {
            throw new AccessDeniedException(message);
        }
        return garage;
    }
}

