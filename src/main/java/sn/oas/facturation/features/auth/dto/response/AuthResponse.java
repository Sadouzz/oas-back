package sn.oas.facturation.features.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record AuthResponse(
        String token,
        @JsonIgnore String refreshToken,
        String tokenType,
        String username,
        String role,
        Long garageId,
        String garageName,
        java.util.Set<String> permissions
) {
    public static AuthResponse of(String token, String refreshToken, String username, String role, Long garageId, String garageName) {
        return new AuthResponse(token, refreshToken, "Bearer", username, role, garageId, garageName, java.util.Set.of());
    }

    public static AuthResponse of(String token, String username, String role, Long garageId, String garageName) {
        return new AuthResponse(token, null, "Bearer", username, role, garageId, garageName, java.util.Set.of());
    }

    public AuthResponse withPermissions(org.springframework.security.core.userdetails.UserDetails user) {
        if (!(user instanceof sn.oas.facturation.features.user.data.entity.Agent agent)) return this;
        var effective = java.util.Arrays.stream(sn.oas.facturation.features.user.data.enums.GaragePermission.values())
                .filter(agent::hasPermission).map(Enum::name).collect(java.util.stream.Collectors.toUnmodifiableSet());
        return new AuthResponse(token, refreshToken, tokenType, username, role, garageId, garageName, effective);
    }
}
