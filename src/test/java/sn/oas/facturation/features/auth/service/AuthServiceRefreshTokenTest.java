package sn.oas.facturation.features.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import sn.oas.facturation.features.auth.data.entity.RefreshTokenSession;
import sn.oas.facturation.features.auth.data.repository.RefreshTokenSessionRepository;
import sn.oas.facturation.features.client.repository.ClientRepository;
import sn.oas.facturation.features.connectionHistory.service.ConnectionHistoryService;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.notification.service.ClientEmailTemplateService;
import sn.oas.facturation.features.notification.service.EmailService;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.user.service.UserService;
import sn.oas.facturation.security.JwtUtil;
import sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService;

@ExtendWith(MockitoExtension.class)
class AuthServiceRefreshTokenTest {
    private static final String USERNAME = "agent@oas.sn";
    private static final String TOKEN_ID = "old-token-id";
    private static final String FAMILY_ID = "device-family-id";

    @Mock AuthenticationManager authenticationManager;
    @Mock ConnectionHistoryService connectionHistoryService;
    @Mock HttpServletRequest httpRequest;
    @Mock UserService userService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtUtil jwtUtil;
    @Mock UserRepository userRepository;
    @Mock ClientRepository clientRepository;
    @Mock GarageRepository garageRepository;
    @Mock DocumentNumberGeneratorService documentNumberGeneratorService;
    @Mock EmailService emailService;
    @Mock ClientEmailTemplateService clientEmailTemplateService;
    @Mock LoginRateLimiter loginRateLimiter;
    @Mock RefreshTokenSessionRepository refreshTokenSessionRepository;

    @InjectMocks AuthServiceImpl service;

    @Test
    void refreshConsumesOldTokenAndIssuesAnotherTokenInSameFamily() {
        User user = new User();
        user.setUsername(USERNAME);
        RefreshTokenSession session = new RefreshTokenSession(TOKEN_ID, FAMILY_ID, USERNAME,
                Instant.now().plusSeconds(60));
        when(jwtUtil.isRefreshToken("old-refresh")).thenReturn(true);
        when(jwtUtil.getUsernameFromToken("old-refresh")).thenReturn(USERNAME);
        when(jwtUtil.getRefreshTokenId("old-refresh")).thenReturn(TOKEN_ID);
        when(jwtUtil.getRefreshTokenFamilyId("old-refresh")).thenReturn(FAMILY_ID);
        when(refreshTokenSessionRepository.findByTokenIdAndFamilyId(TOKEN_ID, FAMILY_ID))
                .thenReturn(Optional.of(session));
        when(refreshTokenSessionRepository.consumeIfActive(any(), any())).thenReturn(1);
        when(userRepository.findFirstByUsername(USERNAME)).thenReturn(Optional.of(user));
        when(jwtUtil.generateRefreshToken(any(), any(), any())).thenReturn("next-refresh");
        when(jwtUtil.generateToken(USERNAME)).thenReturn("next-access");

        var response = service.refreshToken("old-refresh");

        assertEquals("next-access", response.token());
        assertEquals("next-refresh", response.refreshToken());
        verify(refreshTokenSessionRepository).consumeIfActive(eq(TOKEN_ID), any());
        verify(refreshTokenSessionRepository).save(any(RefreshTokenSession.class));
        verify(jwtUtil).generateRefreshToken(eq(USERNAME), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(FAMILY_ID));
    }

    @Test
    void replayedRefreshRevokesTheWholeDeviceFamily() {
        RefreshTokenSession session = new RefreshTokenSession(TOKEN_ID, FAMILY_ID, USERNAME,
                Instant.now().plusSeconds(60));
        ReflectionTestUtils.setField(session, "consumedAt", Instant.now().minusSeconds(1));
        when(jwtUtil.isRefreshToken("old-refresh")).thenReturn(true);
        when(jwtUtil.getUsernameFromToken("old-refresh")).thenReturn(USERNAME);
        when(jwtUtil.getRefreshTokenId("old-refresh")).thenReturn(TOKEN_ID);
        when(jwtUtil.getRefreshTokenFamilyId("old-refresh")).thenReturn(FAMILY_ID);
        when(refreshTokenSessionRepository.findByTokenIdAndFamilyId(TOKEN_ID, FAMILY_ID))
                .thenReturn(Optional.of(session));
        when(refreshTokenSessionRepository.consumeIfActive(any(), any())).thenReturn(0);

        assertThrows(BadCredentialsException.class, () -> service.refreshToken("old-refresh"));

        verify(refreshTokenSessionRepository).revokeFamily(any(), any());
    }
}
