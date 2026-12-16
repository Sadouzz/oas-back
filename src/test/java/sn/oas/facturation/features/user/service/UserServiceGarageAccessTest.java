package sn.oas.facturation.features.user.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.features.user.dto.request.UserUpdateRequest;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.shared.exception.ResourceNotFoundException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceGarageAccessTest {
    @Mock
    private UserRepository users;

    @InjectMocks
    private UserServiceImpl service;

    private Agent master;

    @BeforeEach
    void authenticateMaster() {
        master = agent(1L, Role.MASTER);
        when(users.findFirstByUsername("master")).thenReturn(Optional.of(master));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "master", null, List.of(new SimpleGrantedAuthority("ROLE_MASTER"))));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void masterCannotReadOrArchiveAnAgentFromAnotherGarage() {
        Agent otherAgent = agent(2L, Role.AGENT);
        when(users.findById(12L)).thenReturn(Optional.of(otherAgent));

        assertTrue(service.findById(12L).isEmpty());
        assertThrows(ResourceNotFoundException.class, () -> service.archiveUser(12L));
        verify(users, never()).save(otherAgent);
    }

    @Test
    void masterCannotPromoteAnAgentToSuperAgent() {
        Agent localAgent = agent(1L, Role.AGENT);
        when(users.findById(12L)).thenReturn(Optional.of(localAgent));

        var request = new UserUpdateRequest(null, null, null, null, Role.SUPER_AGENT, null);
        assertThrows(AccessDeniedException.class, () -> service.updateUser(12L, request));
        verify(users, never()).save(localAgent);
    }

    @Test
    void masterWithoutGarageCannotListUsers() {
        master.setGarage(null);
        assertThrows(AccessDeniedException.class, () -> service.getAllUsers(0, 10));
    }

    private Agent agent(Long garageId, Role role) {
        Garage garage = new Garage();
        garage.setId(garageId);
        return Agent.builder().garage(garage).role(role).build();
    }
}
