package vn.loc.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import vn.loc.IntegrationTest;

class AuthTest extends IntegrationTest {

    private static final String SESSIONS = "/api/v1/security/sessions";

    @Test
    void newCustomerGetsAnEmptyAccount() {
        var customer = customerWith(0);

        http(customer).get().uri("/api/v1/accounts/me").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.accountNo").isEqualTo(customer.phone())
                .jsonPath("$.availableBalance").isEqualTo(Map.of("amount", "0", "currency", "VND"));
    }

    @Test
    void phoneNumberCanOnlyRegisterOnce() {
        String phone = newPhone();
        register(phone);

        assertThat(post("register", """
                {"phoneProof": "%s", "fullName": "Other", "pin": "246810"}""".formatted(phoneProof(phone, "REGISTER")))).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void unknownPhoneAndWrongPinLookTheSame() {
        String phone = newPhone();
        register(phone);

        assertThat(login(phone, "000000")).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(login(newPhone(), "000000")).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(login(phone, PIN)).isEqualTo(HttpStatus.OK);
    }

    @Test
    void reusedRefreshTokenEndsTheWholeSession() {
        Tokens first = register(newPhone());
        Tokens second = http().post().uri("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .body(refreshBody(first.refreshToken())).exchange().expectStatus().isOk()
                .expectBody(Tokens.class).returnResult().getResponseBody();

        assertThat(post("refresh", refreshBody(first.refreshToken()))).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(post("refresh", refreshBody(second.refreshToken()))).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void logoutEndsTheSession() {
        Tokens tokens = register(newPhone());

        assertThat(post("logout", refreshBody(tokens.refreshToken()))).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(post("refresh", refreshBody(tokens.refreshToken()))).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void customerSeesDevicesAndSignsOthersOut() {
        String phone = newPhone();
        register(phone);
        Answer web = signIn(phone, PIN, "Chrome trên Windows", null);
        Answer app = signIn(phone, PIN, "iPhone của Hà", UUID.randomUUID());
        var here = as(app);

        Answer sessions = get(here, SESSIONS);
        assertThat(sessions.body().size()).isEqualTo(3);
        assertThat(sessions.body().get(0).path("device").asString()).isEqualTo("iPhone của Hà");
        assertThat(sessions.body().get(0).path("current").asBoolean()).isTrue();
        assertThat(sessions.body().get(1).path("current").asBoolean()).isFalse();

        String id = sessions.body().get(1).path("id").asString();
        assertThat(call(as(signIn(newRegisteredPhone(), PIN, null, null)), HttpMethod.DELETE, SESSIONS + "/" + id, null).status())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(refresh(web)).isEqualTo(HttpStatus.OK);
        assertThat(call(here, HttpMethod.DELETE, SESSIONS, null).status()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(get(here, SESSIONS).body().size()).isEqualTo(1);
        assertThat(refresh(web)).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(refresh(app)).isEqualTo(HttpStatus.OK);
    }

    @Test
    void oneSessionCanBeEnded() {
        String phone = newRegisteredPhone();
        Answer web = signIn(phone, PIN, "Chrome trên Windows", null);
        var here = as(signIn(phone, PIN, "iPhone", UUID.randomUUID()));
        String id = get(here, SESSIONS).body().get(1).path("id").asString();

        assertThat(call(here, HttpMethod.DELETE, SESSIONS + "/" + id, null).status()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(refresh(web)).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(call(here, HttpMethod.DELETE, SESSIONS + "/" + id, null).status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void phoneThatSignsInAgainReplacesItsLastSession() {
        String phone = newRegisteredPhone();
        UUID device = UUID.randomUUID();
        Answer first = signIn(phone, PIN, "iPhone", device);
        Answer second = signIn(phone, PIN, "iPhone", device);

        assertThat(get(as(second), SESSIONS).body().size()).isEqualTo(2);
        assertThat(refresh(first)).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void changingThePinNeedsTheOldOneAndEndsOtherSessions() {
        String phone = newRegisteredPhone();
        Answer web = signIn(phone, PIN, "Chrome trên Windows", null);
        Answer app = signIn(phone, PIN, "iPhone", UUID.randomUUID());

        assertThat(changePin(app, "000000", "135790").text("code")).isEqualTo("wrong_pin");
        assertThat(changePin(app, PIN, PIN).text("code")).isEqualTo("pin_unchanged");
        assertThat(changePin(app, PIN, "135790").status()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(refresh(web)).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(refresh(app)).isEqualTo(HttpStatus.OK);
        assertThat(login(phone, PIN)).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(login(phone, "135790")).isEqualTo(HttpStatus.OK);
    }

    private String newRegisteredPhone() {
        String phone = newPhone();
        register(phone);
        return phone;
    }

    private Answer signIn(String phone, String pin, String device, UUID deviceId) {
        var body = json.createObjectNode().put("phone", phone).put("pin", pin).put("device", device)
                .put("deviceId", deviceId == null ? null : deviceId.toString());
        return post(http(), "/api/v1/auth/login", body.toString());
    }

    private RestTestClient as(Answer session) {
        return http().mutate().defaultHeader("Authorization", "Bearer " + session.text("accessToken")).build();
    }

    private Answer changePin(Answer session, String pin, String newPin) {
        return call(as(session), HttpMethod.PUT, "/api/v1/security/pin", """
                {"pin": "%s", "newPin": "%s"}""".formatted(pin, newPin));
    }

    private HttpStatusCode refresh(Answer session) {
        return post("refresh", refreshBody(session.text("refreshToken")));
    }

    private HttpStatusCode login(String phone, String pin) {
        return post("login", """
                {"phone": "%s", "pin": "%s"}""".formatted(phone, pin));
    }

    private static String refreshBody(String token) {
        return """
                {"refreshToken": "%s"}""".formatted(token);
    }

    private HttpStatusCode post(String path, String body) {
        return http().post().uri("/api/v1/auth/" + path).contentType(MediaType.APPLICATION_JSON).body(body)
                .exchange().returnResult(Void.class).getStatus();
    }
}
