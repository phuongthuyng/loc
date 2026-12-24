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

    private String spent(Customer customer) {
        var line = get(http(customer), "/api/v1/finance/months/" + YearMonth.now(Vietnam.ZONE)).body().path("categories").path(0);
        return line.path("category").asString() + " " + line.path("spent").path("amount").asString();
    }
}
