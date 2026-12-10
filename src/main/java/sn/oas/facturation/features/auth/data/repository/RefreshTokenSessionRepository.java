package sn.oas.facturation.features.auth.data.repository;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.oas.facturation.features.auth.data.entity.RefreshTokenSession;

public interface RefreshTokenSessionRepository extends JpaRepository<RefreshTokenSession, Long> {

    Optional<RefreshTokenSession> findByTokenIdAndFamilyId(String tokenId, String familyId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RefreshTokenSession s set s.consumedAt = :now "
            + "where s.tokenId = :tokenId and s.consumedAt is null and s.revokedAt is null and s.expiresAt > :now")
    int consumeIfActive(@Param("tokenId") String tokenId, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RefreshTokenSession s set s.revokedAt = :now "
            + "where s.familyId = :familyId and s.revokedAt is null")
    int revokeFamily(@Param("familyId") String familyId, @Param("now") Instant now);

    @Modifying
    @Query("delete from RefreshTokenSession s where s.expiresAt <= :now or s.revokedAt is not null")
    int deleteExpiredOrRevoked(@Param("now") Instant now);
}
