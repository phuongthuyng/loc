package vn.loc.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import vn.loc.IntegrationTest;

class AuthTest extends IntegrationTest {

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
                {"phone": "%s", "fullName": "Other", "pin": "123456"}""".formatted(phone))).isEqualTo(HttpStatus.CONFLICT);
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
                .body(refreshBody(first)).exchange().expectStatus().isOk()
                .expectBody(Tokens.class).returnResult().getResponseBody();

        assertThat(post("refresh", refreshBody(first))).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(post("refresh", refreshBody(second))).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void logoutEndsTheSession() {
        Tokens tokens = register(newPhone());

        assertThat(post("logout", refreshBody(tokens))).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(post("refresh", refreshBody(tokens))).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private HttpStatusCode login(String phone, String pin) {
        return post("login", """
                {"phone": "%s", "pin": "%s"}""".formatted(phone, pin));
    }

    private static String refreshBody(Tokens tokens) {
        return """
                {"refreshToken": "%s"}""".formatted(tokens.refreshToken());
    }

    private HttpStatusCode post(String path, String body) {
        return http().post().uri("/api/v1/auth/" + path).contentType(MediaType.APPLICATION_JSON).body(body)
                .exchange().returnResult(Void.class).getStatus();
    }
}
