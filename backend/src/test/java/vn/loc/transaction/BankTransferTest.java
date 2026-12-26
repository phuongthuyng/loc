package vn.loc.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import vn.loc.bank.BankReply.Result;
import vn.loc.shared.Crypto;
import vn.loc.shared.Money;

/** One test per row of the "which event changes what" table in the design. */
class BankTransferTest extends TransferTest {

    private static final long AMOUNT = 300_000;

    private final String toAccount = newBankAccount();

    @Test
    void acceptedThenConfirmedByCallback() {
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        assertThat(sent.status()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(sent.body().path("money").path("amount").asString()).isEqualTo("300000");
        waitFor(sent.id(), "PENDING");
        assertMoney(customer, 1_000_000, AMOUNT);

        assertThat(callback(sent, "evt-" + sent.id(), "SUCCEEDED", AMOUNT)).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(statusOf(sent.id())).isEqualTo("SUCCEEDED");
        assertMoney(customer, 700_000, 0);
        assertThat(entriesOf(sent.id())).isEqualTo(1);
    }

    @Test
    void sameCallbackTwiceIsBookedOnce() {
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        waitFor(sent.id(), "PENDING");

        callback(sent, "evt-" + sent.id(), "SUCCEEDED", AMOUNT);
        callback(sent, "evt-" + sent.id(), "SUCCEEDED", AMOUNT);
        callback(sent, "evt-other-" + sent.id(), "SUCCEEDED", AMOUNT);

        assertThat(entriesOf(sent.id())).isEqualTo(1);
        assertMoney(customer, 700_000, 0);
    }

    @Test
    void rejectedRightAwayReleasesTheHold() {
        bank.onSubmit(toAccount, Result.REJECTED);
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);

        waitFor(sent.id(), "FAILED");

        assertMoney(customer, 1_000_000, 0);
        assertThat(entriesOf(sent.id())).isZero();
    }

    @Test
    void rejectedByCallbackReleasesTheHold() {
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        waitFor(sent.id(), "PENDING");

        callback(sent, "evt-" + sent.id(), "REJECTED", AMOUNT);

        assertThat(statusOf(sent.id())).isEqualTo("FAILED");
        assertMoney(customer, 1_000_000, 0);
    }

    @Test
    void noAnswerKeepsTheMoneyHeldUntilTheBankConfirms() {
        bank.onSubmit(toAccount, Result.NO_ANSWER);
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        waitFor(sent.id(), "UNKNOWN");
        assertMoney(customer, 1_000_000, AMOUNT);

        bank.onQuery(toAccount, Result.SUCCEEDED);

        waitFor(sent.id(), "SUCCEEDED");
        assertMoney(customer, 700_000, 0);
        assertThat(bank.submitsTo(toAccount)).as("never sent again").isEqualTo(1);
    }

    @Test
    void sameTransferCannotBeSentWhileTheFirstOneIsOpen() {
        bank.onSubmit(toAccount, Result.NO_ANSWER);
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        waitFor(sent.id(), "UNKNOWN");

        assertThat(send(customer).body().path("code").asString()).isEqualTo("transfer_in_progress");
        assertMoney(customer, 1_000_000, AMOUNT);
    }

    @Test
    void silenceAfterAcceptanceBecomesUnknownNotFailed() {
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        waitFor(sent.id(), "PENDING");

        waitFor(sent.id(), "UNKNOWN");

        assertMoney(customer, 1_000_000, AMOUNT);
    }

    @Test
    void transferTheBankNeverReceivedIsSentAgainWithTheSameReference() {
        bank.onSubmit(toAccount, Result.NO_ANSWER);
        bank.onQuery(toAccount, Result.NOT_FOUND);
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        waitFor(sent.id(), "UNKNOWN");

        bank.onSubmit(toAccount, Result.SUCCEEDED);

        waitFor(sent.id(), "SUCCEEDED");
        assertThat(bank.submitsTo(toAccount)).isGreaterThanOrEqualTo(2);
        assertThat(entriesOf(sent.id())).isEqualTo(1);
        assertMoney(customer, 700_000, 0);
    }

    @Test
    void successAfterFailureChangesNothingAndIsKeptForReview() {
        bank.onSubmit(toAccount, Result.REJECTED);
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        waitFor(sent.id(), "FAILED");

        callback(sent, "evt-" + sent.id(), "SUCCEEDED", AMOUNT);

        assertThat(statusOf(sent.id())).isEqualTo("FAILED");
        assertThat(outcomeOf("evt-" + sent.id())).isEqualTo("NEEDS_REVIEW");
        assertMoney(customer, 1_000_000, 0);
    }

    @Test
    void callbackWithAnotherAmountIsNotApplied() {
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        waitFor(sent.id(), "PENDING");

        callback(sent, "evt-" + sent.id(), "SUCCEEDED", AMOUNT - 1);

        assertThat(statusOf(sent.id())).isNotEqualTo("SUCCEEDED");
        assertThat(outcomeOf("evt-" + sent.id())).isEqualTo("AMOUNT_MISMATCH");
        assertMoney(customer, 1_000_000, AMOUNT);
    }

    @Test
    void forgedOrOldCallbackIsRefused() {
        var customer = customerWith(1_000_000);
        Answer sent = send(customer);
        String body = event(sent, "evt-" + sent.id(), "SUCCEEDED", AMOUNT);
        long now = Instant.now().getEpochSecond();
        long sixMinutesAgo = now - 360;

        assertThat(post(now, Crypto.sign("wrong-secret", now, body), body)).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(post(sixMinutesAgo, Crypto.sign(CALLBACK_SECRET, sixMinutesAgo, body), body))
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(entriesOf(sent.id())).isZero();
    }

    private Answer send(Customer customer) {
        return transfer(customer, newKey(), "VCB", toAccount, AMOUNT);
    }

    private void waitFor(UUID id, String status) {
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(50))
                .untilAsserted(() -> assertThat(statusOf(id)).isEqualTo(status));
    }

    private void assertMoney(Customer customer, long ledgerAmount, long reserved) {
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(ledgerAmount));
        assertThat(balance(customer).reserved()).isEqualTo(Money.vnd(reserved));
    }

    private HttpStatusCode callback(Answer sent, String eventId, String status, long amount) {
        String body = event(sent, eventId, status, amount);
        long now = Instant.now().getEpochSecond();
        return post(now, Crypto.sign(CALLBACK_SECRET, now, body), body);
    }

    private static String event(Answer sent, String eventId, String status, long amount) {
        return """
                {"eventId": "%s", "reference": "%s", "providerRef": "BNK-%s", "status": "%s", "amount": %d, "currency": "VND"}"""
                .formatted(eventId, sent.text("reference"), sent.id(), status, amount);
    }

    private HttpStatusCode post(long timestamp, String signature, String body) {
        return http().post().uri("/api/v1/callbacks/bank").contentType(MediaType.APPLICATION_JSON)
                .header("X-Timestamp", String.valueOf(timestamp)).header("X-Signature", signature).body(body)
                .exchange().returnResult(Void.class).getStatus();
    }

    private String outcomeOf(String eventId) {
        return jdbc.sql("SELECT outcome FROM provider_events WHERE event_id = :id").param("id", eventId)
                .query(String.class).single();
    }
}
