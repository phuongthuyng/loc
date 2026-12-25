package vn.loc.staff;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.shared.ApiException;
import vn.loc.shared.SecretBox;

/**
 * One employee for each role and a second admin, for trying the product. Their codes are shown by the API, because
 * nobody has their phones.
 */
@RestController
@ConditionalOnBooleanProperty("loc.demo.enabled")
class DemoStaff implements ApplicationRunner {

    private record Person(String email, String fullName, StaffRole role) {
    }

    record Code(String code) {
    }

    private static final List<Person> PEOPLE = List.of(
            new Person("quan.do@loc.example", "Đỗ Minh Quân", StaffRole.ADMIN),
            new Person("thao.hoang@loc.example", "Hoàng Thu Thảo", StaffRole.ADMIN),
            new Person("chi.le@loc.example", "Lê Khánh Chi", StaffRole.OPERATIONS),
            new Person("trang.phan@loc.example", "Phan Thu Trang", StaffRole.APPLICATION_REVIEWER),
            new Person("bao.tran@loc.example", "Trần Gia Bảo", StaffRole.FRAUD_ANALYST),
            new Person("my.nguyen@loc.example", "Nguyễn Hà My", StaffRole.ACCOUNTANT),
            new Person("anh.ta@loc.example", "Tạ Đức Anh", StaffRole.SUPPORT));

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final SecretBox secrets;
    private final String password;

    DemoStaff(JdbcClient jdbc, PasswordEncoder encoder, SecretBox secrets, @Value("${loc.demo.staff-password}") String password) {
        if (password.length() < 12) {
            throw new IllegalArgumentException("loc.demo.staff-password needs at least 12 characters");
        }
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.secrets = secrets;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        String hash = encoder.encode(password);
        for (Person person : PEOPLE) {
            jdbc.sql("""
                    INSERT INTO staff_users (id, email, full_name, role, status, password_hash, totp_secret_encrypted)
                    VALUES (:id, :email, :name, :role, 'ACTIVE', :hash, :secret)
                    ON CONFLICT (email) DO UPDATE SET password_hash = excluded.password_hash""")
                    .param("id", UUID.randomUUID()).param("email", person.email()).param("name", person.fullName())
                    .param("role", person.role().name()).param("hash", hash)
                    .param("secret", secrets.encrypt(Totp.newSecret())).update();
        }
    }

    @GetMapping("/api/v1/staff/auth/demo-staff")
    List<Person> people() {
        return PEOPLE;
    }

    @GetMapping("/api/v1/staff/auth/demo-code")
    Code code(@RequestParam String email) {
        if (PEOPLE.stream().noneMatch(person -> person.email().equals(email))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "staff_not_found", "This is not a demo employee");
        }
        String secret = jdbc.sql("SELECT totp_secret_encrypted FROM staff_users WHERE email = :email")
                .param("email", email).query(String.class).single();
        return new Code(Totp.code(secrets.decrypt(secret), Totp.step(Instant.now())));
    }
}
