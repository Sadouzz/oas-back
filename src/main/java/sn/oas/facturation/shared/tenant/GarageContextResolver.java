package sn.oas.facturation.shared.tenant;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.security.RoleAuthorities;

@Component
@RequiredArgsConstructor
public class GarageContextResolver {
    private final GarageRepository garageRepository;

    public Garage resolveCurrentGarage() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Agent agent) {
            if (agent.getRole() == Role.SUPER_AGENT) {
                String header = selectedGarageHeader();
                if (header == null || header.isBlank()) {
                    throw new AccessDeniedException("Un garage doit être sélectionné pour cette opération.");
                }
                long selectedId = GarageContextPolicy.parseSelectedGarageId(header);
                return garageRepository.findById(selectedId)
                        .orElseThrow(() -> new AccessDeniedException("Le garage sélectionné n’existe pas."));
            }
            return requireGarage(agent.getGarage(), "Votre compte n’est associé à aucun garage.");
        }
        if (authentication != null && authentication.getPrincipal() instanceof Technicien technician) {
            return requireGarage(technician.getGarage(), "Votre compte technicien n’est associé à aucun garage.");
        }
        throw new AccessDeniedException("Aucun garage autorisé n’est associé à cette opération.");
    }

    public Garage resolveStaffRequest(Long requestedGarageId) {
        Garage current = resolveCurrentGarage();
        if (requestedGarageId != null && !requestedGarageId.equals(current.getId())) {
            throw new AccessDeniedException("Le garage demandé ne correspond pas au garage courant.");
        }
        return current;
    }

    public Garage resolveClientSelectedGarage(Long requestedGarageId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean client = RoleAuthorities.hasRole(authentication, "CLIENT");
        if (!client || requestedGarageId == null || requestedGarageId <= 0) {
            throw new AccessDeniedException("Le choix d’un garage est requis pour cette réservation.");
        }
        return garageRepository.findById(requestedGarageId)
                .orElseThrow(() -> new AccessDeniedException("Le garage sélectionné n’existe pas."));
    }

    public void assertGarageInCurrentContext(Garage target) {
        Garage current = resolveCurrentGarage();
        if (target == null || target.getId() == null || !current.getId().equals(target.getId())) {
            throw new AccessDeniedException("Cette ressource n’appartient pas au garage courant.");
        }
    }

    private Garage requireGarage(Garage garage, String message) {
        if (garage == null || garage.getId() == null || garage.getId() <= 0) {
            throw new AccessDeniedException(message);
        }
        return garage;
    }

    private String selectedGarageHeader() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) return null;
        return attributes.getRequest().getHeader("X-Garage-ID");
    }
}
