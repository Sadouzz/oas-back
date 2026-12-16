package sn.oas.facturation.features.auth.data.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import sn.oas.facturation.features.auth.data.entity.RefreshTokenSession;

@SpringBootTest
@ActiveProfiles("test")
class RefreshTokenSessionRepositoryIntegrationTest {

    @Autowired
    private RefreshTokenSessionRepository sessions;

    @Test
    @Transactional
    void tokenCanBeConsumedOnlyOnceAndRevocationAndCleanupPersist() {
        sessions.deleteAll();
        Instant now = Instant.now();
        sessions.saveAndFlush(new RefreshTokenSession("single-use-token", "single-device-family",
                "agent@oas.sn", now.plusSeconds(300)));

        assertEquals(1, sessions.consumeIfActive("single-use-token", now));
        assertEquals(0, sessions.consumeIfActive("single-use-token", now.plusSeconds(1)));
        assertNotNull(sessions.findByTokenIdAndFamilyId("single-use-token", "single-device-family")
                .orElseThrow().getConsumedAt());

        assertEquals(1, sessions.revokeFamily("single-device-family", now.plusSeconds(2)));
        assertEquals(1, sessions.deleteExpiredOrRevoked(now.plusSeconds(3)));
        assertEquals(0, sessions.count());
    }
}
