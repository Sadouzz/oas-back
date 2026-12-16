package sn.oas.facturation.shared.tenant;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;

/** Shared, repository-free rules for interpreting the authenticated garage context. */
public final class GarageContextPolicy {
    public static final long NO_GARAGE_SCOPE = -1L;

    private GarageContextPolicy() {}

    public static Long filterGarageId(Authentication authentication, String selectedGarageHeader) {
        if (authentication == null || !authentication.isAuthenticated()) return null;
        if (authentication.getPrincipal() instanceof Agent agent) {
            if (agent.getRole() == Role.SUPER_AGENT) {
                if (selectedGarageHeader == null || selectedGarageHeader.isBlank()) return NO_GARAGE_SCOPE;
                return parseSelectedGarageId(selectedGarageHeader);
            }
            return positiveGarageId(agent.getGarage() == null ? null : agent.getGarage().getId());
        }
        if (authentication.getPrincipal() instanceof Technicien technician) {
            return positiveGarageId(technician.getGarage() == null ? null : technician.getGarage().getId());
        }
        return null;
    }

    public static long parseSelectedGarageId(String header) {
        try {
            if (header == null || header.isBlank()) throw new NumberFormatException();
            long id = Long.parseLong(header.trim());
            if (id > 0) return id;
        } catch (NumberFormatException ignored) {
            // Return one consistent client error for absent, malformed and non-positive IDs.
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "X-Garage-ID invalide.");
    }

    private static Long positiveGarageId(Long garageId) {
        return garageId != null && garageId > 0 ? garageId : NO_GARAGE_SCOPE;
    }
}
