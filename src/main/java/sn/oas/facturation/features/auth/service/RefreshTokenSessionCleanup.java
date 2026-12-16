package sn.oas.facturation.features.auth.service;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.oas.facturation.features.auth.data.repository.RefreshTokenSessionRepository;

@Component
@RequiredArgsConstructor
public class RefreshTokenSessionCleanup {

    private final RefreshTokenSessionRepository sessions;

    @Scheduled(cron = "${app.security.refresh-session-cleanup-cron:0 0 3 * * *}")
    @Transactional
    public void removeInactiveSessions() {
        sessions.deleteExpiredOrRevoked(Instant.now());
    }
}
