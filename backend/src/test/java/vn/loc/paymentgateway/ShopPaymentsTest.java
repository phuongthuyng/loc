package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import vn.loc.shared.Vietnam;

/** What a customer pays in a shop shows up in their own overview. */
class ShopPaymentsTest extends GatewayTest {

    @Test
    void paymentFromALocAccountIsSpendingAndRefundsLowerIt() {
        var shop = shop();
        var payer = customerWith(1_000_000);
        String payment = request(shop, newKey(), 300_000).text("id");
        payFrom(payer, payment);

        eventually(() -> assertThat(spent(payer)).as("the name of the shop says coffee").isEqualTo("FOOD 300000"));
        refund(shop, payment, 100_000);
        eventually(() -> assertThat(spent(payer)).isEqualTo("FOOD 200000"));
    }

    @Test
    void orderIsPaidAfterTheAppApprovesIt() {
        var payer = customerWith(500_000);
        String payment = request(shop(), newKey(), 300_000).text("id");
        Answer order = post(http(payer), "/api/v1/web-orders/payments", "{\"paymentId\": \"" + payment + "\"}");
        assertThat(order.text("kind")).isEqualTo("PAYMENT");
        assertThat(balance(payer).available().amount()).isEqualByComparingTo("500000");

        post(http(payer), "/api/v1/web-orders/" + order.text("id") + "/approval", "{\"pin\": \"" + PIN + "\"}");

        assertThat(get(http(), "/api/v1/payments/" + payment).text("status")).isEqualTo("SUCCEEDED");
        assertThat(balance(payer).available().amount()).isEqualByComparingTo("200000");
        assertThat(post(http(payer), "/api/v1/web-orders/payments", "{\"paymentId\": \"" + payment + "\"}").text("code"))
                .isEqualTo("payment_paid");
    }

    private String spent(Customer customer) {
        var line = get(http(customer), "/api/v1/finance/months/" + YearMonth.now(Vietnam.ZONE)).body().path("categories").path(0);
        return line.path("category").asString() + " " + line.path("spent").path("amount").asString();
    }
}
