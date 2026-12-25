package vn.loc.staff;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.SecretBox;

/** Who works here and with which role. One admin alone cannot give power to anyone. */
@Service
class StaffMembers implements ApprovalHandler {

    private static final String INVITE = "STAFF_INVITE";
    private static final String CHANGE_ROLE = "STAFF_ROLE_CHANGE";
    private static final String STAFF = "STAFF";
    private static final int FEWEST_ADMINS = 2;

    record Member(UUID id, String email, String fullName, StaffRole role, String status, OffsetDateTime lastSignInAt) {
    }

    record Authenticator(String secret, String uri) {
    }

    private final JdbcClient jdbc;
    private final Approvals approvals;
    private final StaffSessions sessions;
    private final AuditLog audit;
    private final PasswordEncoder encoder;
    private final SecretBox secrets;
    private final StaffProperties properties;

    StaffMembers(JdbcClient jdbc, Approvals approvals, StaffSessions sessions, AuditLog audit, PasswordEncoder encoder,
            SecretBox secrets, StaffProperties properties) {
        this.jdbc = jdbc;
        this.approvals = approvals;
        this.sessions = sessions;
        this.audit = audit;
        this.encoder = encoder;
        this.secrets = secrets;
        this.properties = properties;
    }

    List<Member> all() {
        return jdbc.sql("SELECT id, email, full_name, role, status, last_sign_in_at FROM staff_users ORDER BY created_at, email")
                .query(Member.class).list();
    }

    @Transactional
    public Approval invite(Staff staff, String email, String fullName, StaffRole role, String reason) {
        UUID id = UUID.randomUUID();
        String address = email.toLowerCase(Locale.ROOT);
        int inserted = jdbc.sql("""
                INSERT INTO staff_users (id, email, full_name, role, status) VALUES (:id, :email, :name, :role, 'INVITED')
                ON CONFLICT (email) DO NOTHING""")
                .param("id", id).param("email", address).param("name", fullName).param("role", role.name()).update();
        if (inserted == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "email_taken", "This email already belongs to an employee");
        }
        return approvals.request(staff, INVITE, STAFF, id, reason, Map.of("name", fullName, "email", address, "role", role.name()));
    }

    @Transactional
    public Approval changeRole(Staff staff, UUID id, StaffRole role, String reason) {
        Member member = active(id);
        if (member.role() == role) {
            throw new ApiException(HttpStatus.CONFLICT, "role_unchanged", "This person already has the role");
        }
        return approvals.request(staff, CHANGE_ROLE, STAFF, id, reason,
                Map.of("name", member.fullName(), "from", member.role().name(), "to", role.name()));
    }

    /** Works at once and with one person, because someone who left must lose access now. */
    @Transactional
    public void lock(Staff staff, UUID id, String reason) {
        if (id.equals(staff.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "own_account", "You cannot lock yourself");
        }
        Member member = active(id);
        requireAdminsWithout(member);
        jdbc.sql("UPDATE staff_users SET status = 'LOCKED' WHERE id = :id").param("id", id).update();
        sessions.revokeAll(id);
        audit.byStaff(staff, "STAFF_LOCKED", STAFF, id, reason, Map.of("status", "ACTIVE"), Map.of("status", "LOCKED"));
    }

    /** The invited person chooses a password and connects their phone. The code from the invitation works once. */
    @Transactional
    public Authenticator setUp(String email, String code, String password) {
        String secret = Totp.newSecret();
        String address = email.toLowerCase(Locale.ROOT);
        Optional<UUID> id = jdbc.sql("""
                UPDATE staff_users SET status = 'ACTIVE', password_hash = :hash, totp_secret_encrypted = :secret,
                    setup_code_hash = NULL, setup_expires_at = NULL
                WHERE email = :email AND status = 'INVITED' AND setup_code_hash = :code AND setup_expires_at > now()
                RETURNING id""")
                .param("hash", encoder.encode(password)).param("secret", secrets.encrypt(secret)).param("email", address)
                .param("code", Crypto.sha256(code)).query(UUID.class).optional();
        if (id.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "setup_code_invalid", "The code is wrong, used or too old");
        }
        audit.bySystem("STAFF_ACTIVATED", STAFF, id.get(), null, null, null);
        return new Authenticator(secret, "otpauth://totp/Loc:" + address + "?secret=" + secret + "&issuer=Loc");
    }

    @Override
    public Set<String> actions() {
        return Set.of(INVITE, CHANGE_ROLE);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<String, String> approved(Approval approval, Staff approver) {
        if (approval.action().equals(INVITE)) {
            String code = Crypto.randomToken();
            jdbc.sql("""
                    UPDATE staff_users SET setup_code_hash = :code, setup_expires_at = now() + :ttl * interval '1 millisecond'
                    WHERE id = :id AND status = 'INVITED'""")
                    .param("code", Crypto.sha256(code)).param("ttl", properties.setupTtl().toMillis())
                    .param("id", approval.targetId()).update();
            return Map.of("setupCode", code);
        }
        Member member = active(approval.targetId());
        requireAdminsWithout(member);
        jdbc.sql("UPDATE staff_users SET role = :role WHERE id = :id")
                .param("role", approval.details().get("to")).param("id", member.id()).update();
        sessions.revokeAll(member.id());
        return Map.of();
    }

    @Override
    public void notApproved(Approval approval) {
        if (approval.action().equals(INVITE)) {
            jdbc.sql("DELETE FROM staff_users WHERE id = :id AND status = 'INVITED'").param("id", approval.targetId()).update();
        }
    }

    private Member active(UUID id) {
        return jdbc.sql("""
                SELECT id, email, full_name, role, status, last_sign_in_at FROM staff_users
                WHERE id = :id AND status = 'ACTIVE' FOR UPDATE""").param("id", id).query(Member.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "staff_not_found", "No active employee has this id"));
    }

    /** With fewer than two admins nobody could approve anything any more. */
    private void requireAdminsWithout(Member member) {
        if (member.role() != StaffRole.ADMIN) {
            return;
        }
        long others = jdbc.sql("SELECT id FROM staff_users WHERE role = 'ADMIN' AND status = 'ACTIVE' ORDER BY id FOR UPDATE")
                .query(UUID.class).list().stream().filter(id -> !id.equals(member.id())).count();
        if (others < FEWEST_ADMINS) {
            throw new ApiException(HttpStatus.CONFLICT, "too_few_admins", "At least two admins have to remain");
        }
    }
}
