package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import vn.loc.bank.BankReply.Result;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.LedgerCheck;
import vn.loc.shared.Money;

class PaymentTest extends GatewayTest {

    @Autowired
    private LedgerCheck check;

    @Test
    void qrPaymentCreditsTheShopMinusTheFee() {
        var shop = shop();
        Answer created = request(shop, "DH1001", 630_000);
        assertThat(created.status()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.body().path("amount").isNumber()).isTrue();
        assertThat(created.text("checkoutUrl")).endsWith("/" + created.text("id"));

        Answer attempt = payByQr(created.text("id"));
        assertThat(attempt.status()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(attempt.text("qrContent")).contains("5406630000").contains(attempt.text("reference"));
        callback(attempt.text("reference"), "SUCCEEDED", 630_000);
        callback(attempt.text("reference"), "SUCCEEDED", 630_000);

        Answer paid = payment(shop, created.text("id"));
        assertThat(paid.text("status")).isEqualTo("SUCCEEDED");
        assertThat(paid.body().path("feeAmount").asInt()).isEqualTo(5_040);
        assertWallet(shop, 624_960, 0);
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void closedRequestCannotBePaidUntilTheShopAsksAgain() {
        var shop = shop();
        String order = newKey();
        String id = request(shop, order, 200_000).text("id");
        String close = "/api/v1/payment-requests/" + id + "/expiry";
        String reference = payByQr(id).text("reference");

        assertThat(post(http(shop), close, null).text("code")).isEqualTo("attempt_in_progress");
        callback(reference, "REJECTED", 200_000);
        assertThat(post(http(shop), close, null).text("status")).isEqualTo("EXPIRED");
        assertThat(payByQr(id).text("code")).isEqualTo("payment_expired");

        assertThat(request(shop, order, 200_000).text("status")).isEqualTo("PENDING");
        callback(payByQr(id).text("reference"), "SUCCEEDED", 200_000);
        assertThat(post(http(shop), close, null).text("code")).isEqualTo("payment_paid");
    }

    @Test
    void shopChoosesHowLongALinkLives() {
        var shop = shop();
        String body = "{\"orderId\": \"%s\", \"amount\": 90000, \"currency\": \"VND\", \"expiresInMinutes\": %d}";

        Answer week = post(http(shop), "/api/v1/payment-requests", body.formatted(newKey(), 10_080));
        assertThat(OffsetDateTime.parse(week.text("expiresAt"))).isAfter(OffsetDateTime.now().plusDays(6));
        assertThat(post(http(shop), "/api/v1/payment-requests", body.formatted(newKey(), 1)).status()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void summaryCountsOnlyPaidOrders() {
        var shop = shop();
        paidOrder(shop, 300_000);
        payFrom(customerWith(200_000), request(shop, newKey(), 200_000).text("id"));
        request(shop, newKey(), 900_000);

        var summary = get(http(shop), "/api/v1/payment-requests/summary").body();

        assertThat(summary.path("days").size()).isEqualTo(7);
        assertThat(summary.path("days").path(6).path("amount").asInt()).isEqualTo(500_000);
        assertThat(summary.path("days").path(6).path("orders").asInt()).isEqualTo(2);
        assertThat(summary.path("createdToday").asInt()).isEqualTo(3);
        assertThat(summary.path("methods").path(0).path("method").asString()).isEqualTo("VIETQR");
    }

    @Test
    void customerPaysFromTheirLocAccount() {
        var shop = shop();
        var payer = customerWith(1_000_000);
        String id = request(shop, newKey(), 630_000).text("id");

        assertThat(call(http(), HttpMethod.POST, "/api/v1/payments/" + id + "/attempts", "{\"method\": \"LOC\"}").text("code"))
                .isEqualTo("login_required");
        assertThat(payFrom(payer, id).status()).isEqualTo(HttpStatus.CREATED);
        assertThat(payFrom(payer, id).text("code")).isEqualTo("payment_paid");

        assertThat(balance(payer).ledger()).isEqualTo(Money.vnd(370_000));
        assertWallet(shop, 624_960, 0);
    }

    @Test
    void notEnoughMoneyLeavesTheOrderOpenForAnotherTry() {
        var shop = shop();
        String id = request(shop, newKey(), 200_000).text("id");

        Answer poor = payFrom(customerWith(1_000), id);
        assertThat(poor.status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(poor.text("code")).isEqualTo("insufficient_funds");

        assertThat(payFrom(customerWith(200_000), id).status()).isEqualTo(HttpStatus.CREATED);
        assertWallet(shop, 198_400, 0);
    }

    @Test
    void newTryHasToWaitUntilTheLastOneIsKnownToHaveFailed() {
        long amount = newAmount();
        bank.onSubmit(amount, Result.NO_ANSWER);
        var shop = shop();
        String id = request(shop, newKey(), amount).text("id");
        payByQr(id);
        eventually(() -> assertThat(attemptStatus(id)).isEqualTo("UNKNOWN"));

        assertThat(payByQr(id).text("code")).isEqualTo("attempt_in_progress");

        bank.onQuery(amount, Result.REJECTED);
        eventually(() -> assertThat(attemptStatus(id)).isEqualTo("FAILED"));
        assertThat(payByQr(id).status()).isEqualTo(HttpStatus.ACCEPTED);
    }

    @Test
    void moneyForAFailedTryIsOwedBackAndTheShopIsPaidOnce() {
        var shop = shop();
        String id = request(shop, newKey(), 300_000).text("id");
        String first = payByQr(id).text("reference");
        callback(first, "REJECTED", 300_000);
        String second = payByQr(id).text("reference");
        callback(second, "SUCCEEDED", 300_000);
        var owed = ledger.systemAccount(AccountKind.CUSTOMER_PAYABLE, Money.VND);
        BigDecimal before = ledger.balance(owed).ledger().amount();

        callback(first, "SUCCEEDED", 300_000);
        assertThat(outcomeOf(first)).isEqualTo("SURPLUS");
        callback(first, "SUCCEEDED", 300_000);
        assertThat(outcomeOf(first)).isEqualTo("IGNORED");

        assertWallet(shop, 297_600, 0);
        assertThat(ledger.balance(owed).ledger().amount().subtract(before)).isEqualByComparingTo(vnd(300_000));
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void twentyPayersAtOncePayOneOrderOnce() throws Exception {
        var shop = shop();
        String id = request(shop, newKey(), 100_000).text("id");
        List<Customer> payers = IntStream.range(0, 20).mapToObj(i -> customerWith(100_000)).toList();

        List<Answer> answers = atOnce(payers.stream().<Callable<Answer>>map(payer -> () -> payFrom(payer, id)).toList());

        assertThat(answers).filteredOn(a -> a.status().equals(HttpStatus.CREATED)).hasSize(1);
        assertThat(payers).filteredOn(p -> balance(p).ledger().equals(Money.vnd(0))).hasSize(1);
        assertWallet(shop, 99_200, 0);
    }

    @Test
    void anOrderHasOnePaymentAndCanBeOpenedAgainAfterItExpired() {
        var shop = shop();
        String key = newKey();
        Answer first = request(http(shop), "DH2002", 50_000, key);
        assertThat(request(http(shop), "DH2002", 50_000, key).text("id")).isEqualTo(first.text("id"));
        assertThat(request(http(shop), "DH2002", 60_000, key).text("code")).isEqualTo("idempotency_conflict");
        assertThat(request(shop, "DH2002", 50_000).text("code")).isEqualTo("order_exists");

        expire(first.text("id"));
        eventually(() -> assertThat(payment(shop, first.text("id")).text("status")).isEqualTo("EXPIRED"));
        assertThat(payByQr(first.text("id")).text("code")).isEqualTo("payment_expired");

        Answer again = request(shop, "DH2002", 50_000);
        assertThat(again.text("id")).isEqualTo(first.text("id"));
        assertThat(again.text("status")).isEqualTo("PENDING");
    }

    @Test
    void orderDoesNotExpireWhileTheBankMayStillConfirm() {
        var shop = shop();
        String id = request(shop, newKey(), 80_000).text("id");
        String reference = payByQr(id).text("reference");
        expire(id);

        callback(reference, "SUCCEEDED", 80_000);

        assertThat(payment(shop, id).text("status")).isEqualTo("SUCCEEDED");
    }

    @Test
    void wrongAmountsAreRefused() {
        var shop = shop();

        assertThat(request(shop, newKey(), 0).status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(request(shop, newKey(), -1).text("code")).isEqualTo("amount_invalid");
    }

    @Test
    void qrChecksumFollowsTheStandard() {
        assertThat(VietQr.crc("123456789")).isEqualTo(0x29B1);
    }

    private void expire(String id) {
        jdbc.sql("UPDATE payments SET expires_at = now() WHERE id = :id").param("id", PublicId.PAYMENT.parse(id)).update();
    }

    private String attemptStatus(String id) {
        return call(http(), HttpMethod.GET, "/api/v1/payments/" + id, null).body().path("lastAttempt").path("status").asString();
    }
}
