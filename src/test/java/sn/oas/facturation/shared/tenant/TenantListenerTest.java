package sn.oas.facturation.shared.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;

class TenantListenerTest {

    private final TenantListener listener = new TenantListener();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void agentWithoutGarageCannotPersistAnUnscopedTenantRecord() {
        authenticate(Agent.builder().role(Role.AGENT).garage(null).build());
        TestTenantAware record = new TestTenantAware();

        assertThrows(AccessDeniedException.class, () -> listener.setGarage(record));
        assertNull(record.getGarage());
    }

    @Test
    void superAgentMustProvideValidSelectedGarageForTenantCreation() {
        authenticate(Agent.builder().role(Role.SUPER_AGENT).garage(null).build());
        TestTenantAware record = new TestTenantAware();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Garage-ID", "invalid");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> listener.setGarage(record));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertNull(record.getGarage());
    }

    @Test
    void superAgentTenantCreationUsesSelectedGarage() {
        authenticate(Agent.builder().role(Role.SUPER_AGENT).garage(null).build());
        TestTenantAware record = new TestTenantAware();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Garage-ID", "52");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        listener.setGarage(record);

        assertEquals(52L, record.getGarage().getId());
    }

    @Test
    void technicianTenantCreationUsesTheirGarage() {
        Garage garage = new Garage();
        garage.setId(41L);
        authenticate(Technicien.builder().garage(garage).build());
        TestTenantAware record = new TestTenantAware();

        listener.setGarage(record);

        assertEquals(41L, record.getGarage().getId());
    }

    private void authenticate(org.springframework.security.core.userdetails.UserDetails principal) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
    }

    private static final class TestTenantAware implements TenantAware {
        private Garage garage;

        @Override
        public Garage getGarage() {
            return garage;
        }

        @Override
        public void setGarage(Garage garage) {
            this.garage = garage;
        }
    }
}
