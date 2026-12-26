package vn.loc.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import vn.loc.IntegrationTest;
import vn.loc.bank.BankReply.Result;
import vn.loc.bank.StatementLine.Direction;

class WalletTest extends IntegrationTest {

    @Test
    void movesMoneyBetweenAccountAndWallet() {
        Customer customer = customerWith(1_000_000);

        assertThat(topUp(customer, null, 400_000).status()).isEqualTo(HttpStatus.CREATED);
        assertThat(wallet(customer)).isEqualTo(400_000);
        assertThat(withdraw(customer, null, 150_000).text("status")).isEqualTo("SUCCEEDED");
        assertThat(wallet(customer)).isEqualTo(250_000);
        assertThat(balance(customer).available().amount()).isEqualByComparingTo(vnd(750_000));

        assertThat(withdraw(customer, null, 250_001).text("code")).isEqualTo("insufficient_funds");
        assertThat(get(http(customer), "/api/v1/wallet/statement").body().size()).isEqualTo(2);
    }

    @Test
    void neverHoldsMoreThanItsLimit() throws Exception {
        Customer customer = customerWith(30_000_000);
        Callable<Answer> topUp = () -> topUp(customer, null, 6_000_000);

        var answers = atOnce(Collections.nCopies(5, topUp));

        assertThat(answers).filteredOn(a -> a.status().equals(HttpStatus.CREATED)).hasSize(3);
        assertThat(answers).filteredOn(a -> a.text("code").equals("wallet_full")).hasSize(2);
        assertThat(wallet(customer)).isEqualTo(18_000_000);
    }

    @Test
    void sendsToAnotherWalletAndTellsTheReceiver() {
        Customer sender = customerWith(500_000);
        Customer receiver = customerWith(0);
        topUp(sender, null, 300_000);

        Answer sent = send(sender, receiver.phone(), 120_000);

        assertThat(sent.text("toName")).isEqualTo("Nguyễn Minh Anh");
        assertThat(wallet(sender)).isEqualTo(180_000);
        assertThat(wallet(receiver)).isEqualTo(120_000);
        assertThat(balance(receiver).available().amount()).isZero();
        assertThat(send(sender, sender.phone(), 1_000).text("code")).isEqualTo("same_account");
        assertThat(get(http(receiver), "/api/v1/wallet/moves/" + sent.text("id")).status()).isEqualTo(HttpStatus.NOT_FOUND);
        eventually(() -> assertThat(get(http(receiver), "/api/v1/notifications").body().toString()).contains("Ví nhận 120.000đ"));
    }

    @Test
    void linksOnlyTheCustomersOwnBankAccount() {
        Customer customer = customerWith(0);
        assertThat(link(customer, "9704000000").text("code")).isEqualTo("account_not_found");
        assertThat(link(customer, "9704000099").text("code")).isEqualTo("bank_name_mismatch");

        String id = link(customer, newAccountNo()).text("id");
        assertThat(topUp(customer, id, 50_000).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(confirm(customer, id, "000000").text("code")).isEqualTo("code_wrong");
        assertThat(confirm(customer, id, "135790").status()).isEqualTo(HttpStatus.OK);
        assertThat(get(http(customer), "/api/v1/wallet").body().path("banks").size()).isEqualTo(1);

        String guessed = link(customer, newAccountNo()).text("id");
        for (int i = 0; i < 3; i++) {
            confirm(customer, guessed, "000000");
        }
        assertThat(confirm(customer, guessed, "135790").text("code")).isEqualTo("code_expired");
    }

    @Test
    void topsUpFromABankOnlyWhenItConfirms() {
        Customer customer = customerWith(0);
        String bankId = linked(customer, newAccountNo());
        long paid = 100_000 + ThreadLocalRandom.current().nextInt(1, 90_000);
        long refused = paid + 1_000_000;
        bank.onSubmit(vnd(paid), Result.NO_ANSWER);
        bank.onSubmit(vnd(refused), Result.REJECTED);

        String id = topUp(customer, bankId, paid).text("id");
        String failed = topUp(customer, bankId, refused).text("id");

        eventually(() -> assertThat(status(customer, id)).isEqualTo("UNKNOWN"));
        eventually(() -> assertThat(status(customer, failed)).isEqualTo("FAILED"));
        assertThat(wallet(customer)).isZero();
        bank.onQuery(vnd(paid), Result.SUCCEEDED);
        eventually(() -> assertThat(status(customer, id)).isEqualTo("SUCCEEDED"));
        assertThat(wallet(customer)).isEqualTo(paid);

        String reference = get(http(customer), "/api/v1/wallet/moves/" + id).text("reference");
        putOnStatement(reference, Direction.IN, paid);
        reconcileToday();
        assertThat(jdbc.sql("SELECT result FROM reconciliation_items WHERE reference = :ref").param("ref", reference)
                .query(String.class).list()).containsExactly("MATCHED");
    }

    @Test
    void withdrawalsHoldTheMoneyAndGiveItBackWhenRefused() {
        Customer customer = customerWith(1_000_000);
        topUp(customer, null, 600_000);
        String slowNo = newAccountNo();
        String closedNo = newAccountNo();
        String slow = linked(customer, slowNo);
        String closed = linked(customer, closedNo);
        bank.onSubmit(closedNo, Result.REJECTED);

        String waiting = withdraw(customer, slow, 200_000).text("id");
        String refused = withdraw(customer, closed, 300_000).text("id");

        eventually(() -> assertThat(status(customer, refused)).isEqualTo("FAILED"));
        assertThat(wallet(customer)).isEqualTo(400_000);
        bank.onQuery(slowNo, Result.SUCCEEDED);
        eventually(() -> assertThat(status(customer, waiting)).isEqualTo("SUCCEEDED"));
        assertThat(wallet(customer)).isEqualTo(400_000);
        assertThat(get(http(customer), "/api/v1/wallet").body().path("ledgerBalance").path("amount").asLong()).isEqualTo(400_000);
    }

    private String linked(Customer customer, String accountNo) {
        String id = link(customer, accountNo).text("id");
        confirm(customer, id, "135790");
        return id;
    }

    private Answer link(Customer customer, String accountNo) {
        return post(http(customer), "/api/v1/wallet/banks", "{\"bank\": \"VCB\", \"accountNo\": \"" + accountNo + "\"}");
    }

    private Answer confirm(Customer customer, String id, String code) {
        return post(http(customer), "/api/v1/wallet/banks/" + id + "/confirmation", "{\"code\": \"" + code + "\"}");
    }

    private Answer topUp(Customer customer, String bankId, long amount) {
        return call(http(customer), HttpMethod.POST, "/api/v1/wallet/top-ups", move(bankId, amount));
    }

    private Answer withdraw(Customer customer, String bankId, long amount) {
        return call(http(customer), HttpMethod.POST, "/api/v1/wallet/withdrawals", move(bankId, amount));
    }

    private Answer send(Customer customer, String phone, long amount) {
        return post(http(customer), "/api/v1/wallet/transfers",
                "{\"phone\": \"%s\", \"amount\": %d, \"note\": \"Ca phe\", \"pin\": \"%s\"}".formatted(phone, amount, PIN));
    }

    private String status(Customer customer, String id) {
        return get(http(customer), "/api/v1/wallet/moves/" + id).text("status");
    }

    private long wallet(Customer customer) {
        return get(http(customer), "/api/v1/wallet").body().path("balance").path("amount").asLong();
    }

    private static String move(String bankId, long amount) {
        return "{\"bankId\": %s, \"amount\": %d, \"pin\": \"%s\"}".formatted(bankId == null ? null : '"' + bankId + '"', amount, PIN);
    }

    private static String newAccountNo() {
        return "97" + ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000) + "5";
    }
}
