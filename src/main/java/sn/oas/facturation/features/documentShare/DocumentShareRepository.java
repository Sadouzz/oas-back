package sn.oas.facturation.features.documentShare;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.Optional;

interface DocumentShareRepository extends JpaRepository<DocumentShare, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from DocumentShare s where s.tokenHash = :hash")
    Optional<DocumentShare> verrouiller(@Param("hash") String hash);

    @Modifying
    @Query("delete from DocumentShare s where s.expiresAt <= :now")
    void purger(@Param("now") Instant now);
}
