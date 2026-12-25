package vn.loc.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.loc.IntegrationTest;
import vn.loc.shared.SecretBox;

class StaffAccessTest extends IntegrationTest {

    private static final String PASSWORD = "mot-mat-khau-thu-dai";

    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private SecretBox secrets;

    @Test
    void passwordAndCodeOpenASessionThatSignOutEnds() {
        String secret = Totp.newSecret();
        String email = employeeWith(secret);
        String code = Totp.code(secret, Totp.step(Instant.now()));

        Answer session = signIn(email, PASSWORD, code);
        assertThat(session.status()).isEqualTo(HttpStatus.OK);
        var employee = new Employee(null, email, session.text("accessToken"));
        assertThat(get(http(employee), "/api/v1/staff/me").text("email")).isEqualTo(email);

        assertThat(signIn(email, PASSWORD, code).text("code")).as("same code again").isEqualTo("wrong_credentials");

        post(http(employee), "/api/v1/staff/sign-out", null);
        assertThat(get(http(employee), "/api/v1/staff/me").status()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void fiveWrongTriesLockTheAccount() {
        String secret = Totp.newSecret();
        String email = employeeWith(secret);
        String code = Totp.code(secret, Totp.step(Instant.now()));

        for (int i = 0; i < 4; i++) {
            assertThat(signIn(email, "sai-mat-khau-roi", code).text("code")).isEqualTo("wrong_credentials");
        }
        assertThat(signIn(email, "sai-mat-khau-roi", code).text("code")).isEqualTo("sign_in_locked");
        assertThat(signIn(email, PASSWORD, code).text("code")).as("even with the right password").isEqualTo("sign_in_locked");
    }

    @Test
    void portalCookieIsHiddenFromScriptsAndUselessForOtherSites() {
        String secret = Totp.newSecret();
        String email = employeeWith(secret);
        String cookie = http().post().uri("/api/v1/staff/auth/browser-sign-in").contentType(MediaType.APPLICATION_JSON)
                .body(credentials(email, PASSWORD, Totp.code(secret, Totp.step(Instant.now()))))
                .exchange().expectStatus().isNoContent().returnResult(Void.class).getResponseHeaders().getFirst("Set-Cookie");
        assertThat(cookie).contains("HttpOnly", "SameSite=Strict", "Path=/api/v1/staff");
        var browser = http().mutate().defaultHeader("Cookie", cookie.split(";")[0]).build();
        var portal = browser.mutate().defaultHeader("X-Loc-Portal", "1").build();

        assertThat(get(browser, "/api/v1/staff/me").status()).as("without the header").isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(get(portal, "/api/v1/staff/me").body().path("permissions").toString()).contains("VIEW_TRANSACTIONS");

        post(portal, "/api/v1/staff/sign-out", null);
        assertThat(get(portal, "/api/v1/staff/me").status()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void customersAndEmployeesCannotUseEachOthersTokens() {
        assertThat(get(http(customerWith(0)), "/api/v1/staff/me").status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(get(http(), "/api/v1/staff/me").status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(get(http(employee("ADMIN")), "/api/v1/transfers").status()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refusalsAreWrittenToTheAuditLog() {
        var support = employee("SUPPORT");

        assertThat(get(http(support), "/api/v1/staff/audit-logs").status()).isEqualTo(HttpStatus.FORBIDDEN);

        assertThat(actionsOf(support)).containsExactly("ACCESS_DENIED");
    }

    @Test
    void auditLogCanBeReadByKindOfAction() {
        var support = employee("SUPPORT");
        get(http(support), "/api/v1/staff/audit-logs");
        String list = "/api/v1/staff/audit-logs?actorId=" + support.id() + "&action=";

        assertThat(get(http(employee("ADMIN")), list + "ACCESS_DENIED,STAFF_LOCKED").body()).hasSize(1);
        assertThat(get(http(employee("ADMIN")), list + "STAFF_LOCKED").body()).isEmpty();
    }

    @Test
    void auditLogCannotBeChanged() {
        assertThatThrownBy(() -> jdbc.sql("UPDATE audit_logs SET reason = 'x'").update()).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM audit_logs").update()).hasMessageContaining("append-only");
    }

    @Test
    void nobodyApprovesTheirOwnRequest() {
        var admin = employee("ADMIN");
        Answer request = changeRole(admin, employee("SUPPORT"));

        Answer own = decide(admin, request);
        assertThat(own.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(own.text("code")).isEqualTo("self_approval");
        assertThat(decide(employee("ACCOUNTANT"), request).status()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void twoAdminsAtOnceDecideOnce() throws Exception {
        var member = employee("SUPPORT");
        Answer request = changeRole(employee("ADMIN"), member);
        var first = employee("ADMIN");
        var second = employee("ADMIN");

        List<Answer> answers = atOnce(List.<Callable<Answer>>of(() -> decide(first, request), () -> decide(second, request)));

        assertThat(answers).filteredOn(a -> a.status().equals(HttpStatus.OK)).hasSize(1);
        assertThat(answers).filteredOn(a -> a.text("code").equals("already_decided")).hasSize(1);
        assertThat(jdbc.sql("SELECT role FROM staff_users WHERE id = :id").param("id", member.id()).query(String.class).single())
                .isEqualTo("OPERATIONS");
    }

    @Test
    void lockedEmployeeIsSignedOutAtOnce() {
        var member = employee("SUPPORT");

        post(http(employee("ADMIN")), "/api/v1/staff/members/" + member.id() + "/lock", "{\"reason\": \"Đã nghỉ việc\"}");

        assertThat(get(http(member), "/api/v1/staff/me").status()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private Answer changeRole(Employee admin, Employee member) {
        return post(http(admin), "/api/v1/staff/members/" + member.id() + "/role-change",
                "{\"role\": \"OPERATIONS\", \"reason\": \"Chuyển nhóm\"}");
    }

    private Answer decide(Employee admin, Answer request) {
        return post(http(admin), "/api/v1/staff/approvals/" + request.text("id") + "/approval", "{}");
    }

    private Answer signIn(String email, String password, String code) {
        return post(http(), "/api/v1/staff/auth/sign-in", credentials(email, password, code));
    }

    private static String credentials(String email, String password, String code) {
        return "{\"email\": \"%s\", \"password\": \"%s\", \"code\": \"%s\"}".formatted(email, password, code);
    }

    private String employeeWith(String secret) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO staff_users (id, email, full_name, role, status, password_hash, totp_secret_encrypted)
                VALUES (:id, :email, 'Nhân viên thử', 'SUPPORT', 'ACTIVE', :hash, :secret)""")
                .param("id", id).param("email", id + "@loc.example").param("hash", encoder.encode(PASSWORD))
                .param("secret", secrets.encrypt(secret)).update();
        return id + "@loc.example";
    }

    private List<String> actionsOf(Employee employee) {
        return jdbc.sql("SELECT action FROM audit_logs WHERE actor_id = :id ORDER BY id").param("id", employee.id())
                .query(String.class).list();
    }
}
