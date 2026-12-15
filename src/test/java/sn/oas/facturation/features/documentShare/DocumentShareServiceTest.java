package sn.oas.facturation.features.documentShare;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DocumentShareServiceTest {
    private static final String TOKEN = "a".repeat(64);
    private final DocumentShareRepository repository = mock(DocumentShareRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final DocumentShareService service = new DocumentShareService(null, null, encoder, repository, null);

    @Test
    void refuseUnNumeroIncorrectPuisConsommeLeLienAuSucces() {
        var partage = DocumentShare.builder().proofHash(encoder.encode("221771234567:012345"))
                .expiresAt(Instant.now().plusSeconds(60)).pdf(new byte[]{1, 2, 3}).build();
        when(repository.verrouiller(anyString())).thenReturn(Optional.of(partage));
        assertNull(service.verifier(TOKEN, "771234568", "012345"));
        assertEquals(1, partage.getAttempts());
        verify(repository, never()).delete(partage);
        assertArrayEquals(new byte[]{1, 2, 3}, service.verifier(TOKEN, "77 123 45 67", "012345"));
        verify(repository).delete(partage);
    }

    @Test
    void refuseUnLienExpireOuDontLesEssaisSontEpuises() {
        var partage = DocumentShare.builder().expiresAt(Instant.EPOCH).build();
        when(repository.verrouiller(anyString())).thenReturn(Optional.of(partage));
        assertNull(service.verifier(TOKEN, "771234567", "012345"));
        partage.setExpiresAt(Instant.now().plusSeconds(60));
        partage.setAttempts(5);
        assertNull(service.verifier(TOKEN, "771234567", "012345"));
        verify(repository, never()).delete(partage);
    }
}
