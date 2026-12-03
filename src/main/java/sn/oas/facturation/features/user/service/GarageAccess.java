package sn.oas.facturation.features.user.service;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.GaragePermission;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.shared.exception.BadRequestException;
import sn.oas.facturation.shared.tenant.TenantAware;

@Component
public class GarageAccess {
    public record PermissionOption(GaragePermission id, String group, String label, Set<Role> defaultRoles, boolean globalWrite) {}

    public static java.util.List<PermissionOption> catalog() {
        return Arrays.stream(GaragePermission.values())
                .map(p -> new PermissionOption(p, p.group(), p.label(), p.defaultRoles(), p.globalWrite())).toList();
    }

    public boolean allowed(String permission) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        GaragePermission requested = GaragePermission.valueOf(permission);
        if (auth.getPrincipal() instanceof Agent agent) {
            if (agent.getRole() != Role.SUPER_AGENT && agent.getGarage() == null
                    && requested != GaragePermission.LABOR_READ) {
                return false;
            }
            return agent.hasPermission(requested);
        }
        return auth.getAuthorities().stream().anyMatch(authority ->
                requested.defaultRoles().stream().anyMatch(role ->
                        authority.getAuthority().equals("ROLE_" + role.name())));
    }

    public static <T extends TenantAware> T inCurrentGarage(T record) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Agent agent
                && agent.getRole() != Role.SUPER_AGENT
                && (agent.getGarage() == null || record.getGarage() == null
                    || !agent.getGarage().getId().equals(record.getGarage().getId()))) {
            throw new AccessDeniedException("Ce dossier appartient à un autre garage.");
        }
        return record;
    }

    public static void update(Agent target, Map<GaragePermission, Boolean> overrides) {
        if (overrides == null) return;
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Agent administrator)) {
            throw new AccessDeniedException("La personnalisation des accès est réservée aux administrateurs du garage.");
        }
        if (administrator.getRole() != Role.SUPER_AGENT
                && (administrator.getRole() != Role.MASTER || administrator.getGarage() == null
                    || target.getGarage() == null
                    || !administrator.getGarage().getId().equals(target.getGarage().getId())
                    || target.getRole() == Role.SUPER_AGENT || target.getRole() == Role.MASTER)) {
            throw new AccessDeniedException("Ce compte ne relève pas de votre périmètre.");
        }
        for (var entry : overrides.entrySet()) {
            if (entry.getValue() == null) throw new BadRequestException("Un droit doit être autorisé ou refusé.");
            if (entry.getValue() && entry.getKey().globalWrite()
                    && (target.getRole() == null || !entry.getKey().defaultRoles().contains(target.getRole()))) {
                throw new AccessDeniedException("Ce droit modifie le catalogue global et reste réservé à ses administrateurs.");
            }
            if (administrator.getRole() == Role.MASTER && entry.getValue()
                    && !administrator.hasPermission(entry.getKey())) {
                throw new AccessDeniedException("Vous ne pouvez pas déléguer un droit que vous ne possédez pas.");
            }
        }
        target.getPermissionOverrides().clear();
        target.getPermissionOverrides().putAll(overrides);
    }
}
