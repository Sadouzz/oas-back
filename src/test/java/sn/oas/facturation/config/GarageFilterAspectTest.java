package sn.oas.facturation.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.hibernate.Filter;
import org.hibernate.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;

class GarageFilterAspectTest {

    private EntityManager entityManager;
    private Session session;
    private Filter filter;
    private GarageFilterAspect aspect;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        entityManager = mock(EntityManager.class);
        session = mock(Session.class);
        filter = mock(Filter.class);
        when(entityManager.unwrap(Session.class)).thenReturn(session);
        when(session.enableFilter("garageFilter")).thenReturn(filter);
        aspect = new GarageFilterAspect();
        ReflectionTestUtils.setField(aspect, "entityManager", entityManager);
        request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void ordinaryAgentIsRestrictedToItsOwnGarageEvenWhenHeaderNamesAnother() {
        Agent agent = agent(Role.AGENT, 41L);
        authenticate(agent);
        request.addHeader("X-Garage-ID", "99");

        aspect.enableGarageFilter();

        verify(filter).setParameter("garageId", 41L);
    }

    @Test
    void agentWithoutGarageGetsAnEmptyGarageScope() {
        authenticate(agent(Role.AGENT, null));

        aspect.enableGarageFilter();

        verify(filter).setParameter("garageId", -1L);
    }

    @Test
    void superAgentWithoutSelectedGarageGetsAnEmptyScope() {
        authenticate(agent(Role.SUPER_AGENT, null));

        aspect.enableGarageFilter();

        verify(filter).setParameter("garageId", -1L);
    }

    @Test
    void superAgentUsesOnlyPositiveNumericGarageIds() {
        authenticate(agent(Role.SUPER_AGENT, null));
        request.addHeader("X-Garage-ID", "52");

        aspect.enableGarageFilter();

        verify(filter).setParameter("garageId", 52L);
    }

    @Test
    void malformedSuperAgentGarageHeaderFailsWithBadRequest() {
        authenticate(agent(Role.SUPER_AGENT, null));
        request.addHeader("X-Garage-ID", "not-a-number");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, aspect::enableGarageFilter);

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void technicianWithoutGarageGetsAnEmptyGarageScope() {
        Technicien technicien = Technicien.builder().garage(null).build();
        authenticate(technicien);

        aspect.enableGarageFilter();

        verify(filter).setParameter("garageId", -1L);
    }

    @Test
    void anonymousRequestDoesNotApplyAnAuthenticatedGarageFilter() {
        aspect.enableGarageFilter();

        verify(session, never()).enableFilter("garageFilter");
    }

    private Agent agent(Role role, Long garageId) {
        Garage garage = null;
        if (garageId != null) {
            garage = new Garage();
            garage.setId(garageId);
        }
        return Agent.builder().role(role).garage(garage).build();
    }

    private void authenticate(org.springframework.security.core.userdetails.UserDetails principal) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
    }
}
