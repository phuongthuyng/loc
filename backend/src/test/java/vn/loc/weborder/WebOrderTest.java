package vn.loc.weborder;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import vn.loc.IntegrationTest;

class WebOrderTest extends IntegrationTest {

    private static final String ORDERS = "/api/v1/web-orders";

    @Test
    void nothingMovesBeforeTheAppApproves() {
        var sender = customerWith(2_000_000);
        var receiver = customerWith(0);
        Answer order = order(sender, "LOC", receiver.phone(), 1_500_000);
        assertThat(order.status()).isEqualTo(HttpStatus.CREATED);
        assertThat(balance(sender).available().amount()).isEqualByComparingTo("2000000");
        assertThat(get(http(sender), "/api/v1/notifications?category=SECURITY").body().get(0).path("body").asString())
                .startsWith("1.500.000đ tới");

        assertThat(approve(sender, order, "000000").text("code")).isEqualTo("wrong_pin");
        assertThat(approve(receiver, order, PIN).status()).isEqualTo(HttpStatus.NOT_FOUND);
        Answer approved = approve(sender, order, PIN);
        assertThat(approved.text("status")).isEqualTo("APPROVED");
        assertThat(get(http(sender), "/api/v1/transfers/" + approved.text("transferId")).text("status")).isEqualTo("SUCCEEDED");
        assertThat(balance(receiver).available().amount()).isEqualByComparingTo("1500000");
        assertThat(approve(sender, order, PIN).text("code")).isEqualTo("order_not_waiting");
        assertThat(balance(receiver).available().amount()).isEqualByComparingTo("1500000");
    }

    @Test
    void refusedCancelledAndLateOrdersCannotBeApproved() {
        var sender = customerWith(1_000_000);
        String to = customerWith(0).phone();
        Answer refused = order(sender, "LOC", to, 1000);
        assertThat(post(http(sender), url(refused) + "/rejection", null).text("status")).isEqualTo("DECLINED");
        Answer cancelled = order(sender, "LOC", to, 1000);
        assertThat(call(http(sender), HttpMethod.DELETE, url(cancelled), null).text("status")).isEqualTo("CANCELLED");
        Answer replaced = order(sender, "LOC", to, 1000);
        Answer late = order(sender, "LOC", to, 1000);
        assertThat(get(http(sender), ORDERS).body().size()).isEqualTo(1);
        jdbc.sql("UPDATE web_orders SET expires_at = now() WHERE id = :id").param("id", UUID.fromString(late.text("id"))).update();
        assertThat(get(http(sender), url(late)).text("status")).isEqualTo("EXPIRED");

        for (Answer order : new Answer[] {refused, cancelled, replaced, late}) {
            assertThat(approve(sender, order, PIN).text("code")).isEqualTo("order_not_waiting");
        }
        assertThat(balance(sender).available().amount()).isEqualByComparingTo("1000000");
    }

    private Answer order(Customer customer, String bank, String accountNo, long amount) {
        return post(http(customer), ORDERS + "/transfers", """
                {"toBank": "%s", "toAccountNo": "%s", "toName": "LE QUOC TUAN", "amount": %d}""".formatted(bank, accountNo, amount));
    }

    private Answer approve(Customer customer, Answer order, String pin) {
        return post(http(customer), url(order) + "/approval", "{\"pin\": \"" + pin + "\"}");
    }

    private static String url(Answer order) {
        return ORDERS + "/" + order.text("id");
    }
}
