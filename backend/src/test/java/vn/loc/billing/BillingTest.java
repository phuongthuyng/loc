package vn.loc.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import vn.loc.IntegrationTest;
import vn.loc.bank.BankReply.Result;
import vn.loc.shared.Vietnam;

class BillingTest extends IntegrationTest {

    @Autowired
    private FakeBills companies;
    @Autowired
    private BillSchedule schedule;

    @Test
    void paysABillOnceWithAVoucher() throws Exception {
        Customer customer = customerWith(1_000_000);
        String code = newCode();
        companies.issue(code, 428_000, 5);
        bank.onSubmit(code, Result.SUCCEEDED);
        Answer bill = add(customer, code);
        String period = bill.body().path("period").path("id").asString();
        Callable<Answer> pay = () -> pay(customer, period, "ACCOUNT", "BILL10K");

        var answers = atOnce(Collections.nCopies(5, pay));

        assertThat(answers).filteredOn(a -> a.status().equals(HttpStatus.CREATED)).hasSize(1);
        eventually(() -> assertThat(period(customer, bill)).isEqualTo("PAID"));
        assertThat(balance(customer).available().amount()).isEqualByComparingTo(vnd(582_000));
        assertThat(bank.submitsTo(code)).isEqualTo(1);
        assertThat(get(http(customer), "/api/v1/bills").body().path("paid").size()).isEqualTo(1);
        eventually(() -> assertThat(get(http(customer), "/api/v1/finance/months/" + YearMonth.now(Vietnam.ZONE)).body().toString()).contains("418000"));

        String second = newCode();
        companies.issue(second, 200_000, 5);
        String next = add(customer, second).body().path("period").path("id").asString();
        assertThat(pay(customer, next, "ACCOUNT", "BILL10K").text("code")).isEqualTo("voucher_used");
        assertThat(pay(customer, next, "WALLET", null).text("code")).isEqualTo("insufficient_funds");
    }

    @Test
    void aRefusedPaymentGivesTheMoneyAndTheVoucherBack() {
        Customer customer = customerWith(1_000_000);
        String code = newCode();
        companies.issue(code, 300_000, 5);
        bank.onSubmit(code, Result.REJECTED);
        Answer bill = add(customer, code);
        String period = bill.body().path("period").path("id").asString();

        String id = pay(customer, period, "ACCOUNT", "BILL10K").text("id");

        eventually(() -> assertThat(get(http(customer), "/api/v1/service-payments/" + id).text("status")).isEqualTo("FAILED"));
        assertThat(period(customer, bill)).isEqualTo("DUE");
        assertThat(balance(customer).available().amount()).isEqualByComparingTo(vnd(1_000_000));
        assertThat(pay(customer, period, "ACCOUNT", "BILL10K").status()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void autopayWarnsADayAheadAndStopsAtItsLimit() {
        Customer customer = customerWith(2_000_000);
        String usual = newCode();
        String high = newCode();
        companies.issue(usual, 400_000, 10);
        companies.issue(high, 900_000, 10);
        bank.onSubmit(usual, Result.SUCCEEDED);
        Answer usualBill = add(customer, usual);
        Answer highBill = add(customer, high);
        autopay(customer, usualBill, 500_000);
        autopay(customer, highBill, 500_000);

        schedule.run(Vietnam.today());
        assertThat(period(customer, usualBill)).isEqualTo("DUE");
        schedule.run(Vietnam.today().plusDays(1));

        eventually(() -> assertThat(period(customer, usualBill)).isEqualTo("PAID"));
        assertThat(period(customer, highBill)).isEqualTo("DUE");
        eventually(() -> assertThat(get(http(customer), "/api/v1/notifications").body().toString())
                .contains("Lộc sắp tự trả hoá đơn", "cao hơn mức tự trả", "Đã tự trả 400.000đ"));
    }

    @Test
    void autopayTriesOnceWhenThereIsNoMoney() {
        Customer customer = customerWith(0);
        String code = newCode();
        companies.issue(code, 400_000, 10);
        Answer bill = add(customer, code);
        autopay(customer, bill, 500_000);

        for (int day = 0; day < 3; day++) {
            schedule.run(Vietnam.today().plusDays(day));
        }

        assertThat(period(customer, bill)).isEqualTo("DUE");
        assertThat(bank.submitsTo(code)).isZero();
        eventually(() -> assertThat(get(http(customer), "/api/v1/notifications").body().toString()).contains("Chưa tự trả được"));
    }

    @Test
    void phoneTopUpCostsLessFromTheAccount() {
        Customer customer = customerWith(500_000);
        String phone = "0912" + ThreadLocalRandom.current().nextInt(100_000, 1_000_000);
        bank.onSubmit(phone, Result.SUCCEEDED);

        Answer offers = get(http(customer), "/api/v1/phone-top-ups/offers?phone=" + phone);
        assertThat(offers.text("name")).isEqualTo("VinaPhone");
        assertThat(offers.body().path("prices").get(2).path("fromAccount").path("amount").asLong()).isEqualTo(97_000);
        assertThat(offers.body().path("prices").get(2).path("fromWallet").path("amount").asLong()).isEqualTo(100_000);

        Answer paid = post(http(customer), "/api/v1/phone-top-ups",
                "{\"phone\": \"%s\", \"amount\": 100000, \"source\": \"ACCOUNT\", \"pin\": \"%s\"}".formatted(phone, PIN));
        assertThat(paid.status()).isEqualTo(HttpStatus.CREATED);
        eventually(() -> assertThat(get(http(customer), "/api/v1/service-payments/" + paid.text("id")).text("status")).isEqualTo("SUCCEEDED"));
        assertThat(balance(customer).ledger().amount()).isEqualByComparingTo(vnd(403_000));
    }

    @Test
    void billsStayPrivate() {
        Customer owner = customerWith(0);
        Customer other = customerWith(1_000_000);
        String code = newCode();
        companies.issue(code, 150_000, 5);
        Answer bill = add(owner, code);

        assertThat(get(http(other), "/api/v1/bills/" + bill.text("id")).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(pay(other, bill.body().path("period").path("id").asString(), "ACCOUNT", null).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(add(owner, newCode()).text("code")).isEqualTo("customer_code_unknown");
        assertThat(call(http(owner), HttpMethod.DELETE, "/api/v1/bills/" + bill.text("id"), null).status()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(get(http(owner), "/api/v1/bills").body().path("bills").size()).isZero();
    }

    private Answer add(Customer customer, String code) {
        return post(http(customer), "/api/v1/bills", "{\"provider\": \"EVNHCM\", \"customerCode\": \"" + code + "\"}");
    }

    private Answer pay(Customer customer, String period, String source, String voucher) {
        return post(http(customer), "/api/v1/bills/periods/" + period + "/payments", "{\"source\": \"%s\", \"voucher\": %s, \"pin\": \"%s\"}"
                .formatted(source, voucher == null ? null : '"' + voucher + '"', PIN));
    }

    private void autopay(Customer customer, Answer bill, long max) {
        assertThat(call(http(customer), HttpMethod.PUT, "/api/v1/bills/" + bill.text("id") + "/autopay",
                "{\"source\": \"ACCOUNT\", \"when\": \"WHEN_ISSUED\", \"max\": %d, \"pin\": \"%s\"}".formatted(max, PIN)).status())
                .isEqualTo(HttpStatus.OK);
    }

    private String period(Customer customer, Answer bill) {
        return get(http(customer), "/api/v1/bills/" + bill.text("id")).body().path("period").path("status").asString();
    }

    private static String newCode() {
        return "PE" + UUID.randomUUID().toString().replaceAll("\\D", "").concat("00000000").substring(0, 8)
                + ThreadLocalRandom.current().nextInt(1000, 10_000);
    }
}
