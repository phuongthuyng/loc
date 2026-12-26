package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import vn.loc.offers.Offers;

/** Orders paid from the wallet or with a card, and the money that comes back for them. */
class PaySourceTest extends GatewayTest {

    @Autowired
    private Offers offers;

    @Test
    void walletPaysAndGetsRefunds() {
        var shop = shop();
        var payer = customerWith(1_000_000);
        topUpWallet(payer, 500_000);
        String payment = request(shop, newKey(), 300_000).text("id");

        assertThat(pay(payer, payment, "\"source\": \"WALLET\"").text("status")).isEqualTo("SUCCEEDED");

        assertThat(walletOf(payer)).isEqualTo(200_000);
        assertThat(balance(payer).ledger().amount()).isEqualByComparingTo(vnd(500_000));
        refund(shop, payment, 200_000);
        assertThat(walletOf(payer)).isEqualTo(400_000);
        String tooMuch = request(shop, newKey(), 600_000).text("id");
        assertThat(pay(payer, tooMuch, "\"source\": \"WALLET\"").text("code")).isEqualTo("insufficient_funds");
    }

    @Test
    void cashbackIsPaidOnceInTheNextMonth() throws Exception {
        var shop = shop();
        var payer = customerWith(1_000_000);
        String payment = request(shop, newKey(), 150_000).text("id");
        String second = request(shop, newKey(), 150_000).text("id");
        assertThat(pay(payer, payment, "\"voucher\": \"CAFE10\"").text("status")).isEqualTo("SUCCEEDED");
        assertThat(pay(payer, second, "\"voucher\": \"CAFE10\"").text("code")).isEqualTo("voucher_used");
        assertThat(get(http(payer), "/api/v1/offers").body().path("cashback").path("amount").asLong()).isEqualTo(15_000);

        offers.payOut(payer.account().userId());
        assertThat(walletOf(payer)).as("not before the month is over").isZero();
        jdbc.sql("UPDATE cashbacks SET month = month - interval '1 month' WHERE user_id = :user")
                .param("user", payer.account().userId()).update();
        Callable<Boolean> payOut = () -> {
            offers.payOut(payer.account().userId());
            return true;
        };
        atOnce(Collections.nCopies(5, payOut));

        assertThat(walletOf(payer)).isEqualTo(15_000);
        eventually(() -> assertThat(get(http(payer), "/api/v1/notifications").body().toString()).contains("Nhận 15.000đ tiền hoàn"));
    }

    @Test
    void aRefundTakesTheCashbackBack() {
        var shop = shop();
        var payer = customerWith(1_000_000);
        String payment = request(shop, newKey(), 150_000).text("id");
        pay(payer, payment, "\"voucher\": \"CAFE10\"");

        refund(shop, payment, 100_000);

        var offered = get(http(payer), "/api/v1/offers").body();
        assertThat(offered.path("cashback").path("amount").asLong()).isZero();
        assertThat(offered.path("vouchers").toString()).doesNotContain("USED");
    }

    @Test
    void cardPaysFromTheAccountWithinItsRules() {
        var payer = customerWith(60_000_000);
        String card = post(http(payer), "/api/v1/cards", "{\"pin\": \"" + PIN + "\"}").text("id");
        String first = request(shop(), newKey(), 200_000).text("id");

        assertThat(pay(payer, first, "\"cardId\": \"" + card + "\"").text("status")).isEqualTo("SUCCEEDED");

        assertThat(balance(payer).available().amount()).isEqualByComparingTo(vnd(59_800_000));
        assertThat(get(http(payer), "/api/v1/offers").body().path("cashback").path("amount").asLong()).isEqualTo(2_000);
        String large = request(shop(), newKey(), 50_000_000).text("id");
        assertThat(pay(payer, large, "\"cardId\": \"" + card + "\"").text("code")).isEqualTo("card_over_limit");
        post(http(payer), "/api/v1/cards/" + card + "/freeze", "{}");
        assertThat(pay(payer, large, "\"cardId\": \"" + card + "\"").status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(pay(customerWith(100_000_000), large, "\"cardId\": \"" + card + "\"").status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private void topUpWallet(Customer customer, long amount) {
        post(http(customer), "/api/v1/wallet/top-ups", "{\"amount\": " + amount + ", \"pin\": \"" + PIN + "\"}");
    }

    private long walletOf(Customer customer) {
        return get(http(customer), "/api/v1/wallet").body().path("balance").path("amount").asLong();
    }

    private Answer pay(Customer payer, String payment, String how) {
        return post(http(payer), "/api/v1/payments/" + payment + "/attempts",
                "{\"method\": \"LOC\", \"pin\": \"" + PIN + "\", " + how + "}");
    }
}
