package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import vn.loc.bank.BankReply.Result;
import vn.loc.bank.StatementLine.Direction;
import vn.loc.ledger.LedgerCheck;
import vn.loc.reconciliation.ReconciliationResults.ClosedDay;

class SettlementTest extends GatewayTest {

    private static final LocalDate DAY = LocalDate.of(2026, 1, 1);

    @Autowired
    private SettlementService service;
    @Autowired
    private LedgerCheck check;

    private final String toAccount = newPhone();

    @Test
    void shopGetsTheDayMinusFeesAndRefunds() {
        var shop = payableShop();
        String order = reconciledOrder(shop, 1_000_000);
        reconciledOrder(shop, 500_000);
        refund(shop, order, 200_000);

        close(shop, DAY);
        JsonNode settlement = latest(shop);
        assertThat(settlement.path("gross").asInt()).isEqualTo(1_500_000);
        assertThat(settlement.path("fee").asInt()).isEqualTo(12_000);
        assertThat(settlement.path("refund").asInt()).isEqualTo(200_000);
        assertThat(settlement.path("net").asInt()).isEqualTo(1_288_000);
        assertThat(settlement.path("status").asString()).isEqualTo("PROCESSING");
        assertWallet(shop, 1_488_000, 1_488_000);

        callback(settlement.path("reference").asString(), "SUCCEEDED", 1_288_000);

        assertThat(statusOf(shop)).isEqualTo("PAID");
        assertWallet(shop, 200_000, 200_000);
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void moneyTheStatementDoesNotShowIsNotPaidOut() {
        var shop = payableShop();
        paidOrder(shop, 1_000_000);

        close(shop, DAY);

        assertThat(latest(shop)).isNull();
        assertThat(get(http(shop), "/api/v1/settlements/upcoming").body().path("waitingForStatement").asInt()).isEqualTo(1_000_000);
    }

    @Test
    void closingADayTwentyTimesPaysOnce() throws Exception {
        var shop = payableShop();
        reconciledOrder(shop, 1_000_000);

        atOnce(IntStream.range(0, 20).<Callable<Object>>mapToObj(i -> () -> {
            close(shop, DAY.plusDays(i % 2));
            return i;
        }).toList());

        assertThat(get(http(shop), "/api/v1/settlements").body()).hasSize(1);
        assertWallet(shop, 992_000, 992_000);
    }

    @Test
    void noAnswerIsAskedAgainAndNeverPaidTwice() {
        bank.onSubmit(toAccount, Result.NO_ANSWER);
        var shop = payableShop();
        reconciledOrder(shop, 1_000_000);
        close(shop, DAY);
        eventually(() -> assertThat(statusOf(shop)).isEqualTo("UNKNOWN"));
        assertWallet(shop, 992_000, 992_000);

        bank.onQuery(toAccount, Result.SUCCEEDED);

        eventually(() -> assertThat(statusOf(shop)).isEqualTo("PAID"));
        assertThat(bank.submitsTo(toAccount)).isEqualTo(1);
        assertWallet(shop, 0, 0);
    }

    @Test
    void lostOrderIsSentAgainThreeTimesThenFails() {
        bank.onSubmit(toAccount, Result.NO_ANSWER);
        bank.onQuery(toAccount, Result.NOT_FOUND);
        var shop = payableShop();
        reconciledOrder(shop, 1_000_000);

        close(shop, DAY);

        eventually(() -> assertThat(statusOf(shop)).isEqualTo("FAILED"));
        assertThat(bank.submitsTo(toAccount)).isEqualTo(4);
        assertWallet(shop, 992_000, 0);
    }

    @Test
    void refusedPayoutIsRepeatedByTwoPeopleWithANewReference() {
        bank.onSubmit(toAccount, Result.REJECTED);
        var shop = payableShop();
        reconciledOrder(shop, 1_000_000);
        close(shop, DAY);
        eventually(() -> assertThat(statusOf(shop)).isEqualTo("FAILED"));
        String reference = latest(shop).path("reference").asString();
        String other = newPhone();
        setPayoutAccount(shop, other, "NGUYEN MINH ANH");

        Answer request = requestPayout(shop);
        assertThat(statusOf(shop)).isEqualTo("FAILED");
        approve(request);

        JsonNode again = latest(shop);
        assertThat(again.path("status").asString()).isEqualTo("PROCESSING");
        assertThat(again.path("reference").asString()).isNotEqualTo(reference);
        assertThat(again.path("toAccountNo").asString()).isEqualTo(other);
        assertWallet(shop, 992_000, 992_000);
    }

    @Test
    void largePayoutWaitsForTwoPeople() {
        var shop = payableShop();
        reconciledOrder(shop, 200_000_000);

        close(shop, DAY);
        assertThat(statusOf(shop)).isEqualTo("CALCULATED");
        assertWallet(shop, 198_400_000, 0);

        Answer request = requestPayout(shop);
        assertThat(approve(request).status()).isEqualTo(HttpStatus.OK);
        assertThat(statusOf(shop)).isEqualTo("PROCESSING");
    }

    @Test
    void payoutMissingOnTheStatementStopsTheNextOne() {
        var shop = payableShop();
        reconciledOrder(shop, 1_000_000);
        close(shop, DAY);
        callback(latest(shop).path("reference").asString(), "SUCCEEDED", 992_000);
        reconciledOrder(shop, 1_000_000);

        close(shop, DAY.plusDays(1));

        assertThat(statusOf(shop)).isEqualTo("CALCULATED");
        assertWallet(shop, 992_000, 0);
    }

    @Test
    void approvalDoesNotCoverAnAccountChangedAfterwards() {
        var shop = payableShop();
        reconciledOrder(shop, 200_000_000);
        close(shop, DAY);
        Answer request = requestPayout(shop);

        setPayoutAccount(shop, newPhone(), "NGUYEN MINH ANH");

        assertThat(approve(request).text("code")).isEqualTo("payout_account_changed");
        assertThat(statusOf(shop)).isEqualTo("CALCULATED");
    }

    @Test
    void cancelledPayoutMovesToTheNextDay() {
        var shop = payableShop();
        reconciledOrder(shop, 200_000_000);
        close(shop, DAY);
        var accountant = employee("ACCOUNTANT");

        assertThat(post(http(accountant), staffUrl(shop, "hold"), "{\"reason\": \"Chờ kiểm tra\"}").text("status")).isEqualTo("HELD");
        assertThat(get(http(accountant), "/api/v1/staff/settlements?status=HELD").body().path(0).path("merchantName").asString())
                .isNotEmpty();
        assertThat(post(http(accountant), staffUrl(shop, "cancellation"), "{\"reason\": \"Tính lại\"}").text("status"))
                .isEqualTo("CANCELLED");
        close(shop, DAY.plusDays(1));

        assertThat(latest(shop).path("periodDate").asString()).isEqualTo("2026-01-02");
        assertThat(latest(shop).path("net").asInt()).isEqualTo(198_400_000);
    }

    @Test
    void refundThatFailsAfterThePayoutComesBackWithTheNextOne() {
        var shop = payableShop();
        String order = reconciledOrder(shop, 1_000_000);
        Answer refund = refund(shop, order, 300_000);
        close(shop, DAY);
        String payout = latest(shop).path("reference").asString();
        callback(payout, "SUCCEEDED", 692_000);
        putOnStatement(payout, Direction.OUT, 692_000);

        callback(refund.text("reference"), "REJECTED", 300_000);
        reconciledOrder(shop, 100_000);
        close(shop, DAY.plusDays(1));

        assertThat(latest(shop).path("adjustment").asInt()).isEqualTo(300_000);
        assertThat(latest(shop).path("net").asInt()).isEqualTo(399_200);
        assertWallet(shop, 399_200, 399_200);
    }

    @Test
    void adjustmentNeedsTwoPeopleAndChangesTheNextPayout() {
        var shop = payableShop();
        reconciledOrder(shop, 1_000_000);

        Answer request = post(http(employee("ACCOUNTANT")), "/api/v1/staff/merchants/" + shop.id() + "/adjustments",
                "{\"amount\": -92000, \"reason\": \"Phí thu thiếu\"}");
        assertWallet(shop, 992_000, 0);
        approve(request);
        assertWallet(shop, 900_000, 0);
        close(shop, DAY);

        assertThat(latest(shop).path("net").asInt()).isEqualTo(900_000);
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void shopStaffAndOtherShopsSeeNothing() {
        var shop = payableShop();
        reconciledOrder(shop, 1_000_000);
        close(shop, DAY);
        String url = "/api/v1/settlements/" + latest(shop).path("id").asString();

        assertThat(get(http(shop), url).body().path("items")).hasSize(1);
        assertThat(get(http(shop()), url).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(get(portal(customerWith(0), shop), "/api/v1/settlements").status().is4xxClientError()).isTrue();
    }

    private Shop payableShop() {
        var shop = shop();
        setPayoutAccount(shop, toAccount, "NGUYEN MINH ANH");
        return shop;
    }

    /** Paid by a bank customer, and on the bank statement. */
    private String reconciledOrder(Shop shop, long amount) {
        String id = request(shop, newKey(), amount).text("id");
        String reference = payByQr(id).text("reference");
        callback(reference, "SUCCEEDED", amount);
        putOnStatement(reference, Direction.IN, amount);
        assertThat(reconcileToday().status()).isEqualTo(HttpStatus.OK);
        return id;
    }

    private void close(Shop shop, LocalDate day) {
        service.close(shop.id(), new ClosedDay(day, OffsetDateTime.now()));
    }

    private JsonNode latest(Shop shop) {
        List<JsonNode> all = get(http(shop), "/api/v1/settlements").body().valueStream().toList();
        return all.isEmpty() ? null : all.getFirst();
    }

    private String statusOf(Shop shop) {
        return latest(shop).path("status").asString();
    }

    private String staffUrl(Shop shop, String action) {
        return "/api/v1/staff/settlements/" + latest(shop).path("id").asString() + "/" + action;
    }

    private Answer requestPayout(Shop shop) {
        return post(http(employee("ACCOUNTANT")), staffUrl(shop, "payout-request"), "{\"reason\": \"Đã kiểm tra\"}");
    }
}
