package vn.loc.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import vn.loc.IntegrationTest;
import vn.loc.shared.Money;

class NotificationTest extends IntegrationTest {

    private static final String URL = "/api/v1/notifications";

    @Autowired
    private Notifications notifications;

    @Test
    void bothSidesHearAboutATransfer() {
        var sender = customerWith(1_000_000);
        var receiver = customerWith(0);
        post(http(sender), "/api/v1/transfers", """
                {"toBank": "LOC", "toAccountNo": "%s", "toName": "A", "amount": 350000, "pin": "%s"}""".formatted(receiver.phone(), PIN));

        eventually(() -> assertThat(titles(receiver)).containsExactly("Nhận 350.000đ"));
        eventually(() -> assertThat(titles(sender)).containsExactly("Đã chuyển 350.000đ"));
        assertThat(get(http(receiver), URL + "/unread").body().path("count").asInt()).isEqualTo(1);
        post(http(receiver), URL + "/read", null);
        assertThat(get(http(receiver), URL + "/unread").body().path("count").asInt()).isZero();
    }

    @Test
    void sameNewsArrivesOnceAndMutedNewsNever() {
        var customer = customerWith(0);
        var user = customer.account().userId();
        notifications.send(user, Category.BUDGET, "x", "Ăn uống sắp hết ngân sách", null, null);
        notifications.send(user, Category.BUDGET, "x", "Ăn uống sắp hết ngân sách", null, null);
        assertThat(titles(customer)).hasSize(1);

        assertThat(call(http(customer), HttpMethod.PUT, URL + "/settings", "{\"OFFER\": false}").body().path("OFFER").asBoolean()).isFalse();
        notifications.send(user, Category.OFFER, "y", "Giảm 20.000đ", null, null);
        assertThat(titles(customer)).hasSize(1);
        assertThat(call(http(customer), HttpMethod.PUT, URL + "/settings", "{\"SECURITY\": false}").status())
                .isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
    }

    @Test
    void amountsReadAsInVietnam() {
        assertThat(Money.vnd(3_500_000).inVietnamese()).isEqualTo("3.500.000đ");
        assertThat(new Money(new BigDecimal("1250.5"), "USD").inVietnamese()).isEqualTo("1.250,50 USD");
    }

    private List<String> titles(Customer customer) {
        return get(http(customer), URL).body().valueStream().map(n -> n.path("title").asString()).toList();
    }
}
