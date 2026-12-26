package vn.loc.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.RestTestClient;
import vn.loc.IntegrationTest;

class OnboardingTest extends IntegrationTest {

    private static final String AUTH = "/api/v1/auth";
    private static final String CHECKS = "/api/v1/staff/identity-checks/";

    @Test
    void threeWrongCodesCloseTheCode() {
        String phone = newPhone();
        Answer sent = send(phone);

        Answer wrong = type(sent, wrongCode(sent));
        assertThat(wrong.text("code")).isEqualTo("wrong_code");
        assertThat(wrong.body().path("triesLeft").asInt()).isEqualTo(2);
        type(sent, wrongCode(sent));
        assertThat(type(sent, wrongCode(sent)).text("code")).isEqualTo("code_locked");
        assertThat(type(sent, code(sent)).text("code")).isEqualTo("code_locked");
        Answer again = send(phone);
        assertThat(again.text("code")).isEqualTo("code_locked");
        assertThat(again.body().path("retryInSeconds").asInt()).isBetween(200, 301);
    }

    @Test
    void fiveCodesInTenMinutesAreEnough() {
        String phone = newPhone();
        for (int i = 0; i < 5; i++) {
            assertThat(send(phone).status()).isEqualTo(HttpStatus.CREATED);
            assertThat(send(phone).text("code")).isIn("code_too_soon", "too_many_codes");
            jdbc.sql("UPDATE phone_codes SET created_at = created_at - interval '70 seconds' WHERE phone = :phone").param("phone", phone).update();
        }
        assertThat(send(phone).text("code")).isEqualTo("too_many_codes");
        jdbc.sql("UPDATE phone_codes SET created_at = created_at - interval '15 minutes' WHERE phone = :phone").param("phone", phone).update();
        assertThat(send(phone).status()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void proofOfANumberWorksOnce() {
        String proof = phoneProof(newPhone(), "REGISTER");
        String body = "{\"phoneProof\": \"%s\", \"fullName\": \"Trần Thu Hà\", \"pin\": \"%s\"}";

        assertThat(post(http(), AUTH + "/register", body.formatted(proof, "111111")).text("code")).isEqualTo("pin_too_easy");
        assertThat(post(http(), AUTH + "/register", body.formatted(proof, PIN)).status()).isEqualTo(HttpStatus.CREATED);
        assertThat(post(http(), AUTH + "/register", body.formatted(proof, PIN)).text("code")).isEqualTo("code_expired");
        assertThat(post(http(), AUTH + "/register", body.formatted(phoneProof(newPhone(), "RESET_PIN"), PIN)).text("code"))
                .isEqualTo("code_expired");
    }

    @Test
    void accountGetsTheNameOnTheCard() {
        String phone = newPhone();
        String proof = phoneProof(phone, "REGISTER");
        String card = newCard("14");
        Answer check = check(proof, card, "Trần Thu Hà");

        assertThat(check.text("status")).isEqualTo("APPROVED");
        assertThat(check.text("cardNumber")).isEqualTo(card.substring(0, 3) + " *** *** " + card.substring(9));
        assertThat(check.text("cardExpiresOn")).isEqualTo("2038-03-14");
        assertThat(open(proof, check, "140398").text("code")).isEqualTo("pin_too_easy");
        var customer = as(open(proof, check, PIN));

        Answer profile = get(customer, "/api/v1/profile");
        assertThat(profile.text("fullName")).isEqualTo("Trần Thu Hà");
        assertThat(profile.body().path("verified").asBoolean()).isTrue();
        assertThat(get(customer, "/api/v1/accounts/me").text("ownerName")).isEqualTo("Trần Thu Hà");
        assertThat(jdbc.sql("SELECT count(*) FROM identity_photos p JOIN identity_checks c ON c.id = p.check_id WHERE c.phone = :phone AND content_encrypted LIKE '%photo%'")
                .param("phone", phone).query(Integer.class).single()).isZero();

        String second = phoneProof(newPhone(), "REGISTER");
        assertThat(check(second, card, "Trần Thu Hà").text("reason")).isEqualTo("CARD_IN_USE");
    }

    @Test
    void employeeDecidesWhenTheFaceIsNotSure() {
        String proof = phoneProof(newPhone(), "REGISTER");
        Answer check = check(proof, newCard("82"), "Vũ Hải Nam");
        assertThat(check.text("status")).isEqualTo("IN_REVIEW");
        assertThat(check.text("answerBy")).isNotEmpty();
        assertThat(open(proof, check, PIN).text("code")).isEqualTo("identity_not_approved");

        var reviewer = http(employee("APPLICATION_REVIEWER"));
        assertThat(get(http(employee("SUPPORT")), CHECKS + check.text("id")).status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(get(reviewer, CHECKS + check.text("id")).body().path("faceScore").asInt()).isEqualTo(82);
        assertThat(get(reviewer, CHECKS + check.text("id") + "/photos/FACE").text("content")).isEqualTo("photo-face");
        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs WHERE action = 'IDENTITY_PHOTO_VIEWED' AND target_id = :id")
                .param("id", check.text("id")).query(Integer.class).single()).isEqualTo(1);
        assertThat(post(reviewer, CHECKS + check.text("id") + "/approval", null).status()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(post(reviewer, CHECKS + check.text("id") + "/rejection", "{\"reason\": \"Muộn\"}").text("code"))
                .isEqualTo("identity_check_decided");

        assertThat(post(http(), AUTH + "/identity-checks/latest", "{\"phoneProof\": \"" + proof + "\"}").text("status")).isEqualTo("APPROVED");
        assertThat(open(proof, check, PIN).status()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void badPhotosAndCardsAreSentBack() {
        String proof = phoneProof(newPhone(), "REGISTER");

        Answer glare = check(proof, newCard("00"), "Đinh Thuỳ Linh");
        assertThat(glare.text("status")).isEqualTo("RETAKE");
        assertThat(glare.text("reason")).isEqualTo("CARD_UNREADABLE");
        assertThat(submit(proof, "https://example.com").text("code")).isEqualTo("card_unreadable");
        assertThat(submit(proof, newCard("14") + "||Lê An|01011960|Nam|Huế|01012015").text("code")).isEqualTo("card_expired");
    }

    @Test
    void customerWithoutACheckCanShowTheCardLater() {
        var customer = http(customerWith(0));
        String photos = """
                {"card": "%s", "front": "photo-front", "back": "photo-back", "face": "photo-face"}""";

        assertThat(get(customer, "/api/v1/profile").body().path("verified").asBoolean()).isFalse();
        assertThat(post(customer, "/api/v1/profile/identity-checks", photos.formatted(qr(newCard("14"), "Lê Văn Khác"))).text("reason"))
                .isEqualTo("NAME_DIFFERS");
        assertThat(post(customer, "/api/v1/profile/identity-checks", photos.formatted(qr(newCard("14"), "Nguyễn Minh Anh"))).text("status"))
                .isEqualTo("APPROVED");
        Answer changed = call(customer, HttpMethod.PUT, "/api/v1/profile", "{\"email\": \"anh@mail.example\", \"address\": \"Quận 3\"}");
        assertThat(changed.body().path("verified").asBoolean()).isTrue();
        assertThat(changed.text("email")).isEqualTo("anh@mail.example");
        assertThat(get(customer, "/api/v1/notifications").body().toString()).contains("Đã định danh xong");

        UUID id = jdbc.sql("SELECT id FROM users WHERE phone = :phone").param("phone", changed.text("phone")).query(UUID.class).single();
        post(http(employee("SUPPORT")), "/api/v1/staff/customers/" + id + "/identity-request", "{\"reason\": \"Ảnh đã cũ\"}");
        Answer asked = get(customer, "/api/v1/profile");
        assertThat(asked.body().path("verified").asBoolean()).isFalse();
        assertThat(asked.body().path("check").path("reason").asString()).isEqualTo("ASKED_AGAIN");
    }

    @Test
    void forgottenPinNeedsThePhoneAndTheFace() {
        String phone = newPhone();
        String proof = phoneProof(phone, "REGISTER");
        Answer session = open(proof, check(proof, newCard("14"), "Trần Thu Hà"), PIN);
        String reset = phoneProof(phone, "RESET_PIN");

        assertThat(newPin(reset, "135790").text("code")).isEqualTo("face_missing");
        assertThat(face(reset, "stranger").text("code")).isEqualTo("face_differs");
        assertThat(face(reset, "photo").status()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(newPin(reset, "140398").text("code")).isEqualTo("pin_too_easy");
        assertThat(newPin(reset, "135790").status()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(newPin(reset, "975310").text("code")).isEqualTo("code_expired");

        assertThat(post(http(), AUTH + "/refresh", "{\"refreshToken\": \"" + session.text("refreshToken") + "\"}").status())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(post(http(), AUTH + "/login", "{\"phone\": \"" + phone + "\", \"pin\": \"135790\"}").status()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void pinCannotBeResetWithoutAKnownFace() {
        String phone = customerWith(0).phone();
        assertThat(face(phoneProofLater(phone), "photo").text("code")).isEqualTo("identity_missing");
    }

    private String phoneProofLater(String phone) {
        jdbc.sql("UPDATE phone_codes SET created_at = created_at - interval '2 minutes' WHERE phone = :phone").param("phone", phone).update();
        return phoneProof(phone, "RESET_PIN");
    }

    private Answer send(String phone) {
        return post(http(), AUTH + "/codes", "{\"phone\": \"" + phone + "\", \"purpose\": \"REGISTER\"}");
    }

    private Answer type(Answer sent, String code) {
        return post(http(), AUTH + "/codes/" + sent.text("id") + "/verification", "{\"code\": \"" + code + "\"}");
    }

    private String code(Answer sent) {
        return secrets.decrypt(jdbc.sql("SELECT code_encrypted FROM phone_codes WHERE id = :id").param("id", UUID.fromString(sent.text("id")))
                .query(String.class).single());
    }

    private String wrongCode(Answer sent) {
        return "%06d".formatted((Integer.parseInt(code(sent)) + 1) % 1_000_000);
    }

    private static String newCard(String lastDigits) {
        return "079198" + ThreadLocalRandom.current().nextInt(1000, 10_000) + lastDigits;
    }

    private static String qr(String card, String name) {
        return card + "||" + name + "|14031998|Nữ|Hội An, Đà Nẵng|15042021";
    }

    private Answer check(String proof, String card, String name) {
        return submit(proof, qr(card, name));
    }

    private Answer submit(String proof, String qr) {
        return post(http(), AUTH + "/identity-checks", """
                {"phoneProof": "%s", "photos": {"card": "%s", "front": "photo-front", "back": "photo-back", "face": "photo-face"}}"""
                .formatted(proof, qr));
    }

    private Answer open(String proof, Answer check, String pin) {
        return post(http(), AUTH + "/register", """
                {"phoneProof": "%s", "identityCheckId": "%s", "pin": "%s"}""".formatted(proof, check.text("id"), pin));
    }

    private Answer face(String proof, String photo) {
        return post(http(), AUTH + "/pin-resets/face", "{\"phoneProof\": \"" + proof + "\", \"face\": \"" + photo + "\"}");
    }

    private Answer newPin(String proof, String pin) {
        return post(http(), AUTH + "/pin-resets", "{\"phoneProof\": \"" + proof + "\", \"newPin\": \"" + pin + "\"}");
    }

    private RestTestClient as(Answer session) {
        return http().mutate().defaultHeader("Authorization", "Bearer " + session.text("accessToken")).build();
    }
}
