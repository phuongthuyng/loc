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
    private String deviceName;
    private UUID deviceId;
    private Instant createdAt = Instant.now();
    private Instant expiresAt;
    private Instant revokedAt;

    protected Session() {
    }

    Session(UUID userId, UUID familyId, Device device, String refreshTokenHash, Instant expiresAt) {
        this.userId = userId;
        this.familyId = familyId;
        this.deviceName = device.name();
        this.deviceId = device.id();
        this.refreshTokenHash = refreshTokenHash;
        this.expiresAt = expiresAt;
    }

    UUID userId() {
        return userId;
    }

    UUID familyId() {
        return familyId;
    }

    Device device() {
        return new Device(deviceId, deviceName);
    }

    Instant createdAt() {
        return createdAt;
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
