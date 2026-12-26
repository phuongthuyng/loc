package vn.loc.payee;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import vn.loc.IntegrationTest;

class RecipientTest extends IntegrationTest {

    private static final String RECIPIENTS = "/api/v1/recipients";

    @Test
    void savedWithTheNameThatTheBankGives() {
        var customer = http(customerWith(0));

        Answer added = post(customer, RECIPIENTS, recipient("BIDV", "12410006735", PIN));
        assertThat(added.status()).isEqualTo(HttpStatus.CREATED);
        assertThat(added.text("name")).isEqualTo("VU NGOC MAI");
        assertThat(added.text("nickname")).isEqualTo("Mai kế toán");
        assertThat(post(customer, RECIPIENTS, recipient("BIDV", "12410006735", PIN)).text("code")).isEqualTo("recipient_exists");

        String url = RECIPIENTS + "/" + added.text("id");
        assertThat(call(customer, HttpMethod.PUT, url, "{\"nickname\": \" \", \"favourite\": false}").body().path("nickname").isNull()).isTrue();
        assertThat(get(customer, url).body().path("changes").size()).isEqualTo(2);
        assertThat(get(http(customerWith(0)), url).status()).isEqualTo(HttpStatus.NOT_FOUND);

        assertThat(call(customer, HttpMethod.DELETE, url, null).status()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(get(customer, RECIPIENTS).body().size()).isZero();
    }

    @Test
    void needsThePinAndARealAccount() {
        var customer = customerWith(0);

        assertThat(post(http(customer), RECIPIENTS, recipient("BIDV", "12410006735", "000000")).text("code")).isEqualTo("wrong_pin");
        assertThat(post(http(customer), RECIPIENTS, recipient("BIDV", "12410000", PIN)).text("code")).isEqualTo("account_not_found");
        assertThat(post(http(customer), RECIPIENTS, recipient("LOC", customer.phone(), PIN)).text("code")).isEqualTo("same_account");
        assertThat(get(http(customer), "/api/v1/banks/LOC/accounts/" + customerWith(0).phone()).text("ownerName")).isEqualTo("Nguyễn Minh Anh");
    }

    private static String recipient(String bank, String accountNo, String pin) {
        return """
                {"bank": "%s", "accountNo": "%s", "nickname": "Mai kế toán", "favourite": true, "pin": "%s"}"""
                .formatted(bank, accountNo, pin);
    }
}
