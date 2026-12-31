package com.civicfix.identity.data;

import com.civicfix.identity.domain.RefreshToken;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** Row lock: two requests with the same token are handled one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshToken t where t.tokenHash = :tokenHash")
    Optional<RefreshToken> findForUpdate(String tokenHash);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update RefreshToken t set t.revokedAt = coalesce(t.revokedAt, :now), t.replacedAt = null
            where t.userId = :userId
            """)
    void revokeAllForUser(Long userId, Instant now);

    /** From now on, no swapped token of this user gets a second chance. */
    @Modifying(flushAutomatically = true)
    @Query("update RefreshToken t set t.replacedAt = null where t.userId = :userId and t.replacedAt is not null")
    void endSecondChances(Long userId);

    @Modifying(flushAutomatically = true)
    @Query("""
            delete from RefreshToken t where t.userId = :userId and t.tokenHash <> :keptHash
            """)
    void deleteOthers(Long userId, String keptHash);

    @Modifying
    @Query("delete from RefreshToken t where t.userId = :userId and t.expiresAt < :now")
    void deleteExpiredForUser(Long userId, Instant now);
}
