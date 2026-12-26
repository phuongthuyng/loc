package vn.loc.identity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "user_credentials")
class Credential implements Persistable<UUID> {

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(15);

    @Id
    private UUID userId;
    private String pinHash;
    private int failedCount;
    private Instant lockedUntil;
    private Instant changedAt;
    private boolean exposed;

    protected Credential() {
    }

    Credential(UUID userId, String pinHash) {
        this.userId = userId;
        this.pinHash = pinHash;
    }

    String pinHash() {
        return pinHash;
    }

    void change(String pinHash) {
        this.pinHash = pinHash;
        changedAt = Instant.now();
        exposed = false;
    }

    /** Somebody else knows the PIN. */
    void expose() {
        exposed = true;
    }

    boolean isExposed() {
        return exposed;
    }

    boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    void recordSuccess() {
        failedCount = 0;
        lockedUntil = null;
    }

    void recordFailure(Instant now) {
        failedCount++;
        if (failedCount >= MAX_FAILURES) {
            failedCount = 0;
            lockedUntil = now.plus(LOCK_TIME);
        }
    }

    @Override
    public UUID getId() {
        return userId;
    }

    @Override
    public boolean isNew() {
        return changedAt == null;
    }

    @PrePersist
    void created() {
        changedAt = Instant.now();
    }
}
