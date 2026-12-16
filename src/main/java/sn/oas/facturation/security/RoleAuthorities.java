package sn.oas.facturation.security;

import org.springframework.security.core.Authentication;

/**
 * Convention unique des autorités métier : chaque rôle est exposé sous ROLE_<NOM>.
 * Les permissions fonctionnelles restent des autorités distinctes et sont vérifiées
 * par GarageAccess.
 */
public final class RoleAuthorities {
    private static final String PREFIX = "ROLE_";

    private RoleAuthorities() {}

    public static String forRole(String role) {
        if (role == null || role.isBlank()) {
            throw new IllegalArgumentException("Le nom du rôle est obligatoire.");
        }
        String normalized = role.startsWith(PREFIX) ? role.substring(PREFIX.length()) : role;
        return PREFIX + normalized;
    }

    public static boolean hasRole(Authentication authentication, String role) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> forRole(role).equals(authority.getAuthority()));
    }

    public static boolean hasAnyRole(Authentication authentication, Iterable<String> roles) {
        if (authentication == null) return false;
        for (String role : roles) {
            if (hasRole(authentication, role)) return true;
        }
        return false;
    }
}
