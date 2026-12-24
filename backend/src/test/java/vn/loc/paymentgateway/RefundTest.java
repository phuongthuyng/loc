package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import vn.loc.bank.BankReply.Result;
import vn.loc.ledger.LedgerCheck;
import vn.loc.shared.Money;

class RefundTest extends GatewayTest {

    @Autowired
    private LedgerCheck check;

    @Test
    void moneyIsHeldThenLeavesTheWalletAndTheFeeStays() {
        var shop = shop();
        String paid = paidOrder(shop, 1_000_000);

        Answer refund = refund(shop, paid, 400_000);
        assertThat(refund.status()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(refund.text("status")).isEqualTo("PROCESSING");
        assertWallet(shop, 992_000, 400_000);

        callback(refund.text("reference"), "SUCCEEDED", 400_000);

        assertThat(refundStatus(shop, refund.text("id"))).isEqualTo("SUCCEEDED");
        assertWallet(shop, 592_000, 0);
        assertThat(payment(shop, paid).text("status")).isEqualTo("SUCCEEDED");
        assertThat(payment(shop, paid).body().path("refundableAmount").asInt()).isEqualTo(600_000);
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void refundToALocAccountIsFinalAtOnce() {
        var shop = shop();
        var payer = customerWith(500_000);
        String id = request(shop, newKey(), 500_000).text("id");
        payFrom(payer, id);

        assertThat(refund(shop, id, 200_000).text("status")).isEqualTo("SUCCEEDED");

        assertThat(balance(payer).ledger()).isEqualTo(Money.vnd(200_000));
        assertWallet(shop, 296_000, 0);
    }

    @Test
    void refundsTogetherNeverExceedThePayment() throws Exception {
        var shop = shop();
        // Another order fills the wallet, so only the limit of this payment can stop the refunds.
        paidOrder(shop, 10_000_000);
        String paid = paidOrder(shop, 1_000_000);

        List<Answer> answers = atOnce(IntStream.range(0, 20).<Callable<Answer>>mapToObj(i ->
                () -> refund(shop, paid, 300_000)).toList());

        assertThat(answers).filteredOn(a -> a.status().equals(HttpStatus.ACCEPTED)).hasSize(3);
        assertThat(answers).filteredOn(a -> a.text("code").equals("amount_invalid")).hasSize(17);
        assertThat(wallet(shop).reserved()).isEqualTo(Money.vnd(900_000));
    }

    @Test
    void walletMustHoldEnoughMoney() {
        var shop = shop();
        String paid = paidOrder(shop, 1_000_000);

        Answer refund = refund(shop, paid, 1_000_000);

        assertThat(refund.status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(refund.text("code")).isEqualTo("wallet_insufficient");
        assertWallet(shop, 992_000, 0);
    }

    @Test
    void repeatedKeyRefundsOnce() {
        var shop = shop();
        String paid = paidOrder(shop, 1_000_000);
        String key = newKey();

        Answer first = refund(http(shop), paid, 100_000, key);
        Answer again = refund(http(shop), paid, 100_000, key);

        assertThat(again.text("id")).isEqualTo(first.text("id"));
        assertThat(wallet(shop).reserved()).isEqualTo(Money.vnd(100_000));
    }

    @Test
    void noAnswerKeepsTheHoldUntilTheBankIsClear() {
        long amount = newAmount();
        bank.onSubmit(amount, Result.NO_ANSWER);
        var shop = shop();
        paidOrder(shop, 2 * amount);
        String paid = paidOrder(shop, 2 * amount);
        long inWallet = wallet(shop).ledger().amount().longValueExact();
        String refund = refund(shop, paid, amount).text("id");
        eventually(() -> assertThat(refundStatus(shop, refund)).isEqualTo("UNKNOWN"));
        assertWallet(shop, inWallet, amount);

        bank.onQuery(amount, Result.SUCCEEDED);

        eventually(() -> assertThat(refundStatus(shop, refund)).isEqualTo("SUCCEEDED"));
        assertWallet(shop, inWallet - amount, 0);
        assertThat(bank.submitsTo(amount)).as("never sent again").isEqualTo(1);
    }

    @Test
    void refusedRefundGivesTheMoneyBackToTheShop() {
        var shop = shop();
        String paid = paidOrder(shop, 1_000_000);
        Answer refund = refund(shop, paid, 500_000);

        callback(refund.text("reference"), "REJECTED", 500_000);

        assertThat(refundStatus(shop, refund.text("id"))).isEqualTo("FAILED");
        assertWallet(shop, 992_000, 0);
        assertThat(refund(shop, paid, 500_000).status()).as("a new refund may follow").isEqualTo(HttpStatus.ACCEPTED);
    }

    @Test
    void unpaidOrderCannotBeRefunded() {
        var shop = shop();
        String id = request(shop, newKey(), 100_000).text("id");

        assertThat(refund(shop, id, 100_000).text("code")).isEqualTo("payment_not_paid");
    }
}
