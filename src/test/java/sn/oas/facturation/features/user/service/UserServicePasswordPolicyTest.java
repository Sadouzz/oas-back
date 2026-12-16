package sn.oas.facturation.features.user.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.shared.exception.BadRequestException;
import sn.oas.facturation.features.garage.repository.GarageRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class UserServicePasswordPolicyTest {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final UserServiceImpl service = new UserServiceImpl(userRepository, mock(GarageRepository.class), passwordEncoder);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void passwordChangeRejectsWeakPasswordBeforeEncodingOrSaving() {
        User user = new User();
        user.setPassword("existing-hash");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("person@example.sn", "unused", List.of()));
        when(userRepository.findFirstByUsername("person@example.sn")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("current-password", "existing-hash")).thenReturn(true);

        assertThrows(BadRequestException.class,
                () -> service.changePasswordForCurrentUser("current-password", "short"));

        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any());
    }
}
