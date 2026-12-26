package vn.loc.identity;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface SessionRepository extends JpaRepository<Session, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Session s where s.refreshTokenHash = :hash")
    Optional<Session> findForUpdate(String hash);

    List<Session> findByFamilyId(UUID familyId, Limit limit);

    @Modifying
    @Query("update Session s set s.revokedAt = :now where s.userId = :userId and s.revokedAt is null")
    void revokeAll(UUID userId, Instant now);

    @Modifying
    @Query("update Session s set s.revokedAt = :now where s.familyId = :familyId and s.revokedAt is null")
    void revokeFamily(UUID familyId, Instant now);

    @Modifying
    @Query("update Session s set s.revokedAt = :now where s.userId = :userId and s.familyId = :familyId and s.revokedAt is null")
    int revokeFamilyOf(UUID userId, UUID familyId, Instant now);

    @Modifying
    @Query("update Session s set s.revokedAt = :now where s.userId = :userId and s.familyId <> :kept and s.revokedAt is null")
    void revokeOthers(UUID userId, UUID kept, Instant now);

    @Modifying
    @Query("update Session s set s.revokedAt = :now where s.userId = :userId and s.deviceId = :deviceId and s.revokedAt is null")
    void revokeDevice(UUID userId, UUID deviceId, Instant now);

    /** One row per session that can still be renewed. */
    @Query("select s from Session s where s.userId = :userId and s.revokedAt is null and s.expiresAt > :now order by s.createdAt desc")
    List<Session> active(UUID userId, Instant now);
}
