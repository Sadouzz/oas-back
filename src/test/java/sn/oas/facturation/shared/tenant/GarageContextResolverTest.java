package sn.oas.facturation.shared.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;

@ExtendWith(MockitoExtension.class)
class GarageContextResolverTest {
    @Mock GarageRepository garageRepository;

    private GarageContextResolver resolver() {
        return new GarageContextResolver(garageRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void regularAgentAlwaysResolvesTheirOwnGarage() {
        Garage garage = garage(41L);
        authenticate(Agent.builder().role(Role.AGENT).garage(garage).build());

        assertEquals(41L, resolver().resolveStaffRequest(41L).getId());
        verifyNoInteractions(garageRepository);
    }

    @Test
    void regularAgentCannotOverrideTheirGarageInTheRequestBody() {
        authenticate(Agent.builder().role(Role.AGENT).garage(garage(41L)).build());

        assertThrows(AccessDeniedException.class, () -> resolver().resolveStaffRequest(99L));
    }

    @Test
    void superAgentMustResolveAnExistingSelectedGarage() {
        Garage garage = garage(52L);
        authenticate(Agent.builder().role(Role.SUPER_AGENT).garage(null).build());
        requestHeader("52");
        when(garageRepository.findById(52L)).thenReturn(Optional.of(garage));

        assertEquals(52L, resolver().resolveCurrentGarage().getId());
        verify(garageRepository).findById(52L);
    }

    @Test
    void superAgentWithoutSelectedGarageIsDenied() {
        authenticate(Agent.builder().role(Role.SUPER_AGENT).garage(null).build());

        assertThrows(AccessDeniedException.class, () -> resolver().resolveCurrentGarage());
        verifyNoInteractions(garageRepository);
    }

    @Test
    void malformedSelectedGarageIsBadRequest() {
        authenticate(Agent.builder().role(Role.SUPER_AGENT).garage(null).build());
        requestHeader("invalid");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> resolver().resolveCurrentGarage());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void authenticatedClientMustSelectAnExistingGarage() {
        authenticate("client", List.of(new SimpleGrantedAuthority("ROLE_CLIENT")));
        Garage garage = garage(9L);
        when(garageRepository.findById(9L)).thenReturn(Optional.of(garage));

        assertEquals(9L, resolver().resolveClientSelectedGarage(9L).getId());
    }

    private void authenticate(Agent agent) {
        authenticate(agent, agent.getAuthorities());
    }

    private void authenticate(Object principal, java.util.Collection<? extends GrantedAuthority> authorities) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities));
    }

    private Garage garage(Long id) {
        Garage garage = new Garage();
        garage.setId(id);
        return garage;
    }

    private void requestHeader(String id) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Garage-ID", id);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}
