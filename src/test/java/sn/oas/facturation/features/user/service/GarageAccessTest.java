package sn.oas.facturation.features.user.service;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static sn.oas.facturation.features.user.data.enums.GaragePermission.INVENTORY_COUNT;
import static sn.oas.facturation.features.user.data.enums.GaragePermission.INVENTORY_READ;
import static sn.oas.facturation.features.user.data.enums.GaragePermission.LABOR_CREATE;

class GarageAccessTest {
    @AfterEach
    void clearSession() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void explicitGrantAndDenialOverrideRoleDefaultsAndCanBeReset() {
        authenticate(agent(Role.SUPER_AGENT, 1L));
        Agent chef = agent(Role.CHEF_ATELIER, 1L);
        Agent magasinier = agent(Role.AGENT_MAGASIN, 1L);

        GarageAccess.update(chef, Map.of(INVENTORY_READ, true));
        GarageAccess.update(magasinier, Map.of(INVENTORY_COUNT, false));
        assertTrue(chef.hasPermission(INVENTORY_READ));
        assertFalse(magasinier.hasPermission(INVENTORY_COUNT));

        GarageAccess.update(magasinier, Map.of());
        assertTrue(magasinier.hasPermission(INVENTORY_COUNT));
    }

    @Test
    void masterCanDelegateInsideGarageButCannotCrossGarageOrDelegateAnUnavailableRight() {
        Agent master = agent(Role.MASTER, 1L);
        Agent chef = agent(Role.CHEF_ATELIER, 1L);
        authenticate(master);

        GarageAccess.update(chef, Map.of(INVENTORY_COUNT, true));
        assertTrue(chef.hasPermission(INVENTORY_COUNT));

        assertThrows(AccessDeniedException.class, () ->
                GarageAccess.update(agent(Role.CHEF_ATELIER, 2L), Map.of(INVENTORY_COUNT, true)));
        assertThrows(AccessDeniedException.class, () ->
                GarageAccess.update(chef, Map.of(LABOR_CREATE, true)));

        master.getPermissionOverrides().put(INVENTORY_COUNT, false);
        assertThrows(AccessDeniedException.class, () ->
                GarageAccess.update(chef, Map.of(INVENTORY_COUNT, true)));
    }

    @Test
    void onlyTheSelectedWarehouseAgentReceivesProformaPermissions() {
        Agent first = agent(Role.AGENT_MAGASIN, 1L);
        Agent second = agent(Role.AGENT_MAGASIN, 1L);
        authenticate(agent(Role.SUPER_AGENT, 1L));

        GarageAccess.update(first, Map.of(
                sn.oas.facturation.features.user.data.enums.GaragePermission.PROFORMA_READ, true,
                sn.oas.facturation.features.user.data.enums.GaragePermission.PROFORMA_CREATE, true));

        authenticate(first);
        assertTrue(new GarageAccess().allowed("PROFORMA_CREATE"));
        assertFalse(new GarageAccess().allowed("PROFORMA_DELETE"));

        authenticate(second);
        assertFalse(new GarageAccess().allowed("PROFORMA_CREATE"));
    }

    private Agent agent(Role role, Long garageId) {
        Garage garage = new Garage();
        garage.setId(garageId);
        return Agent.builder().role(role).garage(garage).build();
    }

    private void authenticate(Agent agent) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(agent, null, agent.getAuthorities()));
    }
}
