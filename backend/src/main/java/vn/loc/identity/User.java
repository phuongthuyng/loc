package vn.loc.identity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
class User {

    @Id
    @GeneratedValue
    private UUID id;
    private String phone;
    private String fullName;
    private String kycStatus = "NONE";
    private String status = "ACTIVE";
    private Instant createdAt = Instant.now();

    protected User() {
    }

    User(String phone, String fullName) {
        this.phone = phone;
        this.fullName = fullName;
    }

    UUID id() {
        return id;
    }

    boolean isActive() {
        return "ACTIVE".equals(status);
    }
}
