package vn.loc.identity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sessions")
class Session {

    @Id
    @GeneratedValue
    private UUID id;
    private UUID userId;
    private UUID familyId;
    private String refreshTokenHash;
    private Instant createdAt = Instant.now();
    private Instant expiresAt;
    private Instant revokedAt;

    protected Session() {
    }

    Session(UUID userId, UUID familyId, String refreshTokenHash, Instant expiresAt) {
        this.userId = userId;
        this.familyId = familyId;
        this.refreshTokenHash = refreshTokenHash;
        this.expiresAt = expiresAt;
    }

    UUID userId() {
        return userId;
    }

    UUID familyId() {
        return familyId;
    }

    boolean isRevoked() {
        return revokedAt != null;
    }

    boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    void revoke(Instant now) {
        revokedAt = now;
    }
}
