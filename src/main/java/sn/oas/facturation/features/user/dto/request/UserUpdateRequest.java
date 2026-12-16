package sn.oas.facturation.features.user.dto.request;

import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.shared.validation.ValidPhone;

public record UserUpdateRequest(
        @ValidPhone String phone,
        String firstName,
        String lastName,
        String email,
        Role role,
        Long garageId,
        java.util.Map<sn.oas.facturation.features.user.data.enums.GaragePermission, Boolean> permissionOverrides
) {
    public UserUpdateRequest(String phone, String firstName, String lastName, String email, Role role, Long garageId) {
        this(phone, firstName, lastName, email, role, garageId, null);
    }
}
