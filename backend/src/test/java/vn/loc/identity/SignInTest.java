package vn.loc.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.RestTestClient;
import vn.loc.IntegrationTest;

class SignInTest extends IntegrationTest {

    private static final String SECURITY = "/api/v1/security";

    @Test
    void strangeDeviceIsReportedAndLockedOut() {
        String phone = newPhone();
        var mine = as(register(phone, "iPhone của Hà", UUID.randomUUID()));
        login(phone, "000000", "Galaxy A54");
        Answer strange = login(phone, PIN, "Galaxy A54");
        assertThat(strange.status()).isEqualTo(HttpStatus.OK);

        Answer history = get(mine, SECURITY + "/sign-ins");
        assertThat(history.body().get(0).path("newDevice").asBoolean()).isTrue();
        assertThat(history.body().get(1).path("outcome").asString()).isEqualTo("WRONG_PIN");
        assertThat(history.body().get(2).path("newDevice").asBoolean()).isFalse();
        assertThat(get(mine, "/api/v1/notifications?category=SECURITY").body().get(0).path("title").asString())
                .isEqualTo("Đăng nhập từ thiết bị lạ");

        String id = history.body().get(0).path("id").asString();
        assertThat(post(mine, SECURITY + "/sign-ins/" + id + "/lock", null).text("answer")).isEqualTo("NOT_MINE");
        assertThat(post(http(), "/api/v1/auth/refresh", "{\"refreshToken\": \"" + strange.text("refreshToken") + "\"}").status())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        // The stranger knows the PIN, so it is worth nothing until there is a new one.
        assertThat(login(phone, PIN, "Galaxy A54").text("code")).isEqualTo("pin_exposed");
        assertThat(call(mine, HttpMethod.PUT, SECURITY + "/pin", "{\"pin\": \"" + PIN + "\", \"newPin\": \"135790\"}").status())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(login(phone, "135790", "iPhone của Hà").status()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void ownDeviceIsNotReportedAgain() {
        String phone = newPhone();
        var mine = as(register(phone, "iPhone", UUID.randomUUID()));
        login(phone, PIN, "Chrome trên Windows");
        String id = get(mine, SECURITY + "/sign-ins").body().get(0).path("id").asString();
        assertThat(post(mine, SECURITY + "/sign-ins/" + id + "/confirmation", null).text("answer")).isEqualTo("MINE");
        login(phone, PIN, "Chrome trên Windows");

        assertThat(get(mine, SECURITY + "/sign-ins").body().get(0).path("newDevice").asBoolean()).isFalse();
        String current = get(mine, SECURITY + "/sign-ins").body().get(2).path("id").asString();
        assertThat(post(mine, SECURITY + "/sign-ins/" + current + "/lock", null).text("code")).isEqualTo("sign_in_is_current");
    }

    @Test
    void browserIsLetInFromTheApp() {
        String phone = newPhone();
        var mine = as(register(phone, "iPhone", UUID.randomUUID()));
        Answer asked = ask("\"" + phone + "\"");

        assertThat(finish(asked, asked.text("secret")).status()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(finish(asked, "guess").status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(answer(http(customerWith(0)), asked, "approval").status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(get(mine, SECURITY + "/web-sign-ins").body().get(0).path("browser").asString()).isEqualTo("Chrome trên Mac");

        assertThat(answer(mine, asked, "approval").status()).isEqualTo(HttpStatus.NO_CONTENT);
        Answer tokens = finish(asked, asked.text("secret"));
        assertThat(get(as(tokens), "/api/v1/accounts/me").text("accountNo")).isEqualTo(phone);
        assertThat(finish(asked, asked.text("secret")).text("code")).isEqualTo("sign_in_expired");
    }

    @Test
    void scannedCodeBelongsToWhoeverSaysYes() {
        var customer = customerWith(0);
        Answer asked = ask("null");
        String view = SECURITY + "/web-sign-ins/" + asked.text("id");
        assertThat(get(http(customer), view).status()).isEqualTo(HttpStatus.OK);

        answer(http(customer), asked, "approval");
        assertThat(get(as(finish(asked, asked.text("secret"))), "/api/v1/accounts/me").text("accountNo")).isEqualTo(customer.phone());
    }

    @Test
    void refusedOrUnknownNumbersNeverGetIn() {
        var customer = customerWith(0);
        Answer asked = ask("\"" + customer.phone() + "\"");
        answer(http(customer), asked, "rejection");
        assertThat(finish(asked, asked.text("secret")).text("code")).isEqualTo("sign_in_declined");

        Answer unknown = ask("\"" + newPhone() + "\"");
        assertThat(finish(unknown, unknown.text("secret")).status()).isEqualTo(HttpStatus.ACCEPTED);
        jdbc.sql("UPDATE web_sign_ins SET expires_at = now() WHERE id = :id").param("id", UUID.fromString(unknown.text("id"))).update();
        assertThat(finish(unknown, unknown.text("secret")).text("code")).isEqualTo("sign_in_expired");
    }

    private Answer ask(String phone) {
        return post(http(), "/api/v1/auth/web-sign-ins", "{\"phone\": " + phone + ", \"browser\": \"Chrome trên Mac\"}");
    }

    private Answer finish(Answer asked, String secret) {
        return post(http(), "/api/v1/auth/web-sign-ins/" + asked.text("id") + "/tokens", "{\"secret\": \"" + secret + "\"}");
    }

    private Answer answer(RestTestClient customer, Answer asked, String answer) {
        return post(customer, SECURITY + "/web-sign-ins/" + asked.text("id") + "/" + answer, null);
    }

    private Answer register(String phone, String device, UUID deviceId) {
        return post(http(), "/api/v1/auth/register", """
                {"phoneProof": "%s", "fullName": "Trần Thu Hà", "pin": "%s", "device": "%s", "deviceId": "%s"}"""
                .formatted(phoneProof(phone, "REGISTER"), PIN, device, deviceId));
    }

    private Answer login(String phone, String pin, String device) {
        return post(http(), "/api/v1/auth/login", """
                {"phone": "%s", "pin": "%s", "device": "%s"}""".formatted(phone, pin, device));
    }

    private RestTestClient as(Answer tokens) {
        return http().mutate().defaultHeader("Authorization", "Bearer " + tokens.text("accessToken")).build();
    }
}
