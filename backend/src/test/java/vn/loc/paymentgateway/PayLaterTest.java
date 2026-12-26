package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.LedgerCheck;
import vn.loc.paylater.FakeCreditBureau;
import vn.loc.paylater.PayLater;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

class PayLaterTest extends GatewayTest {

    private static final String API = "/api/v1/pay-later";

    @Autowired
    private PayLater payLater;
    @Autowired
    private FakeCreditBureau bureau;
    @Autowired
    private LedgerCheck ledgerCheck;

    @Test
    void buysNowAndPaysBackInInstallments() {
        Shop shop = shop();
        Customer buyer = buyer(1_000_000);
        String order = request(shop, newKey(), 1_800_000).text("id");

        assertThat(buy(buyer, order, 3).status()).isEqualTo(HttpStatus.CREATED);
        assertThat(balance(buyer).available()).isEqualTo(Money.vnd(1_000_000));
        assertWallet(shop, 1_785_600, 0);
        assertThat(debt(buyer)).isEqualTo(1_800_000);

        Answer view = get(http(buyer), API);
        assertThat(amount(view, "available")).isEqualTo(4_200_000);
        assertThat(view.body().path("due").path("total").path("amount").asLong()).isEqualTo(618_000);
        assertThat(get(http(buyer), "/api/v1/payments/" + order + "/pay-later").body().path("total").path("amount").asLong()).isEqualTo(1_854_000);
        assertThat(get(http(shop.owner()), "/api/v1/payments/" + order + "/pay-later").status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(get(http(), "/api/v1/payments/" + order + "/pay-later").status()).isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(pay(buyer, 600_000).text("code")).isEqualTo("due_changed");
        Answer paid = pay(buyer, 618_000);
        assertThat(paid.status()).isEqualTo(HttpStatus.CREATED);
        assertThat(balance(buyer).available()).isEqualTo(Money.vnd(382_000));
        assertThat(debt(buyer)).isEqualTo(1_200_000);
        assertThat(amount(get(http(buyer), API), "available")).isEqualTo(4_800_000);
        assertThat(get(http(buyer), API + "/payments/" + paid.text("id")).body().path("lines").path(0).path("number").asInt()).isEqualTo(1);
        assertThat(pay(buyer, 618_000).text("code")).isEqualTo("insufficient_funds");
        assertThat(ledgerCheck.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void neverLendsMoreThanTheLimit() throws Exception {
        Shop shop = shop();
        Customer buyer = buyer(0);
        Callable<Answer> purchase = () -> buy(buyer, request(shop, newKey(), 2_500_000).text("id"), 6);

        var answers = atOnce(Collections.nCopies(4, purchase));

        assertThat(answers).filteredOn(a -> a.status().equals(HttpStatus.CREATED)).hasSize(2);
        assertThat(answers).filteredOn(a -> a.text("code").equals("limit_exceeded")).hasSize(2);
        assertThat(debt(buyer)).isEqualTo(5_000_000);
        assertThat(buy(buyer, request(shop, newKey(), 199_999).text("id"), 1).text("code")).isEqualTo("order_too_small");
    }

    @Test
    void paysADueInstallmentOnlyOnce() throws Exception {
        Customer buyer = buyer(5_000_000);
        buy(buyer, request(shop(), newKey(), 1_800_000).text("id"), 3);
        Callable<Answer> pay = () -> pay(buyer, 618_000);

        // The next installments cost the same, so this pays three of them and nothing twice.
        var answers = atOnce(Collections.nCopies(5, pay));

        assertThat(answers).filteredOn(a -> a.status().equals(HttpStatus.CREATED)).hasSize(3);
        assertThat(debt(buyer)).isZero();
        assertThat(balance(buyer).available()).isEqualTo(Money.vnd(5_000_000 - 1_854_000));
    }

    @Test
    void chargesOneLateFeeAndReportsAfterTenDays() {
        Shop shop = shop();
        String card = newCard("11");
        Customer buyer = buyer(1_000_000, card);
        buy(buyer, request(shop, newKey(), 1_800_000).text("id"), 3);
        dueIn(buyer, -3);

        Answer view = get(http(buyer), API);
        assertThat(view.body().path("due").path("daysLate").asInt()).isEqualTo(3);
        assertThat(view.body().path("due").path("total").path("amount").asLong()).isEqualTo(648_000);
        assertThat(amount(view, "available")).isZero();
        assertThat(buy(buyer, request(shop, newKey(), 300_000).text("id"), 1).text("code")).isEqualTo("pay_later_overdue");
        handle(buyer);
        assertThat(bureau.isClean(card)).isTrue();
        eventually(() -> assertThat(news(buyer)).contains("đã trễ hạn").contains("648.000đ"));

        dueIn(buyer, -10);
        handle(buyer);
        assertThat(bureau.isClean(card)).isFalse();

        assertThat(pay(buyer, 648_000).body().path("lateFee").path("amount").asLong()).isEqualTo(30_000);
        assertThat(debt(buyer)).isEqualTo(1_200_000);
    }

    @Test
    void paysByItselfWhenThereIsEnoughMoney() {
        Customer buyer = buyer(700_000);
        buy(buyer, request(shop(), newKey(), 1_800_000).text("id"), 3);
        call(http(buyer), HttpMethod.PATCH, API, "{\"autopay\": true}");

        dueIn(buyer, 3);
        handle(buyer);
        eventually(() -> assertThat(news(buyer)).contains("Sắp đến hạn"));
        assertThat(debt(buyer)).isEqualTo(1_800_000);

        dueIn(buyer, 0);
        handle(buyer);
        handle(buyer);
        assertThat(debt(buyer)).isEqualTo(1_200_000);
        assertThat(balance(buyer).available()).isEqualTo(Money.vnd(82_000));
        eventually(() -> assertThat(news(buyer)).contains("Đã tự trả 618.000đ"));

        dueIn(buyer, 0);
        handle(buyer);
        assertThat(debt(buyer)).isEqualTo(1_200_000);
        eventually(() -> assertThat(news(buyer)).contains("Chưa tự trả được"));
    }

    @Test
    void lowersTheDebtWhenTheShopRefunds() {
        Shop shop = shop();
        paidOrder(shop, 5_000_000);
        Customer buyer = buyer(1_000_000);
        String order = request(shop, newKey(), 1_800_000).text("id");
        buy(buyer, order, 3);
        pay(buyer, 618_000);

        assertThat(refund(shop, order, 600_000).status().is2xxSuccessful()).isTrue();
        assertThat(debt(buyer)).isEqualTo(600_000);
        Answer view = get(http(buyer), API);
        // One installment was cancelled, and the fee of the other follows the lower price.
        assertThat(view.body().path("due").path("total").path("amount").asLong()).isEqualTo(612_000);

        assertThat(refund(shop, order, 1_200_000).status().is2xxSuccessful()).isTrue();
        assertThat(debt(buyer)).isZero();
        assertThat(balance(buyer).available()).isEqualTo(Money.vnd(1_000_000 - 618_000 + 600_000));
        assertThat(call(http(buyer), HttpMethod.DELETE, API, null).text("status")).isEqualTo("CLOSED");
        assertThat(ledgerCheck.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void refusesWithReasons() {
        String overdue = newCard("12");
        bureau.reportOverdue(overdue);
        Customer debtor = identified(0, overdue);
        assertThat(apply(debtor, 18_500_000).text("status")).isEqualTo("REFUSED");
        assertThat(get(http(debtor), API).body().path("review").path("recordOk").asBoolean()).isFalse();
        assertThat(apply(debtor, 18_500_000).text("code")).isEqualTo("review_too_early");

        Customer young = identified(1_000_000, newCard("14"));
        jdbc.sql("UPDATE users SET created_at = now() - interval '40 days' WHERE id = :id").param("id", young.account().userId()).update();
        Answer refused = apply(young, 18_500_000);
        assertThat(refused.text("status")).isEqualTo("REFUSED");
        assertThat(refused.body().path("review").path("monthsUsed").asInt()).isEqualTo(1);

        assertThat(apply(customerWith(0), 18_500_000).text("code")).isEqualTo("identity_required");
        assertThat(call(http(young), HttpMethod.POST, API + "/applications", """
                {"job": "Thợ gốm", "income": 9000000, "otherPayments": 0, "consent": false}""").status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(buy(young, request(shop(), newKey(), 300_000).text("id"), 1).text("code")).isEqualTo("pay_later_inactive");
    }

    @Test
    void letsTheCustomerChooseALowerLimit() {
        Customer buyer = buyer(0);
        assertThat(call(http(buyer), HttpMethod.PATCH, API, "{\"limit\": 6000001}").text("code")).isEqualTo("limit_invalid");
        assertThat(amount(call(http(buyer), HttpMethod.PATCH, API, "{\"limit\": 1000000}"), "available")).isEqualTo(1_000_000);
        assertThat(buy(buyer, request(shop(), newKey(), 1_000_001).text("id"), 1).text("code")).isEqualTo("limit_exceeded");
    }

    private Customer buyer(long money) {
        return buyer(money, newCard("11"));
    }

    /** Has a limit of six million. */
    private Customer buyer(long money, String card) {
        Customer customer = identified(money, card);
        jdbc.sql("UPDATE users SET created_at = now() - interval '4 months' WHERE id = :id").param("id", customer.account().userId()).update();
        incomeOfThreeMonths(customer);
        assertThat(apply(customer, 18_500_000).text("status")).isEqualTo("OFFERED");
        assertThat(post(http(customer), API + "/activation", "{}").text("status")).isEqualTo("ACTIVE");
        return customer;
    }

    /** One dong a month, given back at once, so the balance stays what the test asked for. */
    private void incomeOfThreeMonths(Customer customer) {
        for (int month = 0; month < 3; month++) {
            jdbc.sql("""
                    WITH entry AS (INSERT INTO journal_entries (id, reference_type, reference_id, purpose, created_at)
                        VALUES (gen_random_uuid(), 'DEPOSIT', gen_random_uuid(), 'TEST', now() - make_interval(months => :month)) RETURNING id)
                    INSERT INTO journal_lines (entry_id, account_id, side, amount, currency)
                    SELECT entry.id, account, side, 1, 'VND' FROM entry, (VALUES (:account, 'CREDIT'), (:account, 'DEBIT')) AS l(account, side)""")
                    .param("month", month).param("account", customer.account().id()).update();
        }
    }

    private Customer identified(long money, String card) {
        Customer customer = customerWith(money);
        assertThat(post(http(customer), "/api/v1/profile/identity-checks", """
                {"card": "%s||Nguyễn Minh Anh|14031998|Nữ|Hội An, Đà Nẵng|15042021", "front": "a", "back": "b", "face": "c"}"""
                .formatted(card)).text("status")).isEqualTo("APPROVED");
        return customer;
    }

    private static String newCard(String lastDigits) {
        return "079198" + ThreadLocalRandom.current().nextInt(1000, 10_000) + lastDigits;
    }

    private Answer apply(Customer customer, long income) {
        return post(http(customer), API + "/applications", """
                {"job": "Nhân viên văn phòng", "income": %d, "otherPayments": 0, "consent": true}""".formatted(income));
    }

    private Answer buy(Customer customer, String order, int installments) {
        return post(http(customer), "/api/v1/payments/" + order + "/attempts", """
                {"method": "LOC", "pin": "%s", "installments": %d}""".formatted(PIN, installments));
    }

    private Answer pay(Customer customer, long amount) {
        return post(http(customer), API + "/payments", "{\"amount\": %d, \"pin\": \"%s\"}".formatted(amount, PIN));
    }

    /** Moves the first open installment. */
    private void dueIn(Customer customer, int days) {
        jdbc.sql("""
                UPDATE pay_later_installments SET due_on = :day WHERE (purchase_id, number) = (
                    SELECT i.purchase_id, i.number FROM pay_later_installments i JOIN pay_later_purchases p ON p.id = i.purchase_id
                    WHERE p.user_id = :user AND i.status = 'DUE' ORDER BY i.due_on LIMIT 1)""")
                .param("day", Vietnam.today().plusDays(days)).param("user", customer.account().userId()).update();
    }

    private void handle(Customer customer) {
        LocalDate today = Vietnam.today();
        payLater.handle(customer.account().userId(), today);
    }

    private long debt(Customer customer) {
        return transaction.execute(status -> ledger.balance(ledger.openIfMissing(Ledger.OwnerType.CUSTOMER, customer.account().userId(),
                AccountKind.CUSTOMER_LOAN, Money.VND))).ledger().amount().longValueExact();
    }

    private static long amount(Answer answer, String field) {
        return answer.body().path(field).path("amount").asLong();
    }

    private String news(Customer customer) {
        return get(http(customer), "/api/v1/notifications").body().toString();
    }
}
