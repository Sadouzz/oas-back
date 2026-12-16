package sn.oas.facturation.features.user.data.entity;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.security.RoleAuthorities;

import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import sn.oas.facturation.features.user.data.enums.GaragePermission;

@Entity
@DiscriminatorValue("AGENT")
@Table(name = "agents")
@FilterDef(name = "garageFilter", parameters = @ParamDef(name = "garageId", type = Long.class))
@Filter(name = "garageFilter", condition = "garage_id = :garageId")
@Data
@NoArgsConstructor
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class Agent extends User{

    @Enumerated(EnumType.STRING)
    @Column(name = "role")
    private Role role;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "garage_id")
    private Garage garage;

    @JsonIgnore
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "agent_permission_overrides", joinColumns = @JoinColumn(name = "agent_id"))
    @MapKeyColumn(name = "permission")
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "allowed", nullable = false)
    @Builder.Default
    private Map<GaragePermission, Boolean> permissionOverrides = new HashMap<>();

    public boolean hasPermission(GaragePermission permission) {
        if (role == null || permission.globalWrite() && !permission.defaultRoles().contains(role)) return false;
        Boolean override = permissionOverrides.get(permission);
        return override == null ? permission.defaultRoles().contains(role) : override;
    }

    /** Signature réutilisable, chiffrée côté application et jamais incluse dans les DTO utilisateur. */
    @JsonIgnore
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @Column(name = "signature_fiche_atelier_chiffree", columnDefinition = "TEXT")
    private String signatureFicheAtelierChiffree;


    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (this.role == null) {
            return List.of();
        }
        return List.of(new SimpleGrantedAuthority(RoleAuthorities.forRole(this.role.name())));
    }
}
