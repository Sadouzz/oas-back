package sn.oas.facturation.features.auth.data.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "refresh_token_sessions", indexes = {
        @Index(name = "idx_refresh_session_family", columnList = "family_id"),
        @Index(name = "idx_refresh_session_user", columnList = "username")
})
@Getter
@NoArgsConstructor
public class RefreshTokenSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "token_id", nullable = false, unique = true, length = 36)
    private String tokenId;

    @Column(name = "family_id", nullable = false, length = 36)
    private String familyId;

    @Column(nullable = false)
    private String username;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    public RefreshTokenSession(String tokenId, String familyId, String username, Instant expiresAt) {
        this.tokenId = tokenId;
        this.familyId = familyId;
        this.username = username;
        this.expiresAt = expiresAt;
    }
}
