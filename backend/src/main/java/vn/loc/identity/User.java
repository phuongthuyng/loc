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

    static final String VERIFIED = "VERIFIED";

    @Id
    @GeneratedValue
    private UUID id;
    private String phone;
    private String fullName;
    private String email;
    private String address;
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

    String phone() {
        return phone;
    }

    String fullName() {
        return fullName;
    }

    String email() {
        return email;
    }

    String address() {
        return address;
    }

    void contact(String email, String address) {
        this.email = email;
        this.address = address;
    }

    boolean isVerified() {
        return VERIFIED.equals(kycStatus);
    }

    /** @param nameOnCard null when it is not confirmed */
    void identity(String kycStatus, String nameOnCard) {
        this.kycStatus = kycStatus;
        if (nameOnCard != null) {
            fullName = nameOnCard;
        }
    }

    boolean isActive() {
        return "ACTIVE".equals(status);
    }
}
