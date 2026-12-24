package vn.loc.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import vn.loc.shared.Money;

class TransferApiTest extends TransferTest {

    @Test
    void transferInsideLocIsFinalAtOnce() {
        var sender = customerWith(500_000);
        var receiver = customerWith(0);

        Answer answer = transfer(sender, newKey(), "LOC", receiver.phone(), 200_000);

        assertThat(answer.status()).isEqualTo(HttpStatus.CREATED);
        assertThat(answer.text("status")).isEqualTo("SUCCEEDED");
        assertThat(answer.text("toName")).as("the real owner, not what the sender typed").isEqualTo("Nguyễn Minh Anh");
        assertThat(balance(sender).ledger()).isEqualTo(Money.vnd(300_000));
        assertThat(balance(receiver).ledger()).isEqualTo(Money.vnd(200_000));
    }

    @Test
    void repeatedKeyReturnsTheFirstAnswer() {
        var sender = customerWith(500_000);
        var receiver = customerWith(0);
        String key = newKey();

        Answer first = transfer(sender, key, "LOC", receiver.phone(), 200_000);
        Answer again = transfer(sender, key, "LOC", receiver.phone(), 200_000);
        Answer changed = transfer(sender, key, "LOC", receiver.phone(), 300_000);

        assertThat(again.id()).isEqualTo(first.id());
        assertThat(changed.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(changed.text("code")).isEqualTo("idempotency_conflict");
        assertThat(balance(sender).ledger()).isEqualTo(Money.vnd(300_000));
    }

    @Test
    void notEnoughMoneyIsRecordedAsFailed() {
        var sender = customerWith(100_000);

        Answer answer = transfer(sender, newKey(), "VCB", newBankAccount(), 100_001);

        assertThat(answer.status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(answer.text("code")).isEqualTo("insufficient_funds");
        assertThat(answer.body().path("transfer").path("status").asString()).isEqualTo("FAILED");
        assertThat(balance(sender).reserved()).isEqualTo(Money.vnd(0));
    }

    @Test
    void wrongPinMovesNothingAndFiveTriesLockThePin() {
        var sender = customerWith(100_000);
        var receiver = customerWith(0);
        for (int i = 0; i < 4; i++) {
            assertThat(transfer(sender, newKey(), "LOC", receiver.phone(), 1_000, "000000").status())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        assertThat(transfer(sender, newKey(), "LOC", receiver.phone(), 1_000, "000000").status()).isEqualTo(HttpStatus.LOCKED);
        assertThat(transfer(sender, newKey(), "LOC", receiver.phone(), 1_000).status()).isEqualTo(HttpStatus.LOCKED);
        assertThat(balance(sender).ledger()).isEqualTo(Money.vnd(100_000));
    }

    @Test
    void customersCannotSeeEachOthersTransfers() {
        var sender = customerWith(100_000);
        var receiver = customerWith(0);
        var stranger = customerWith(0);
        String url = "/api/v1/transfers/" + transfer(sender, newKey(), "LOC", receiver.phone(), 1_000).id();

        http(sender).get().uri(url).exchange().expectStatus().isOk();
        http(stranger).get().uri(url).exchange().expectStatus().isNotFound();
        http().get().uri(url).exchange().expectStatus().isUnauthorized();
    }

    @Test
    void invalidInputIsRefused() {
        var sender = customerWith(100_000);

        assertThat(transfer(sender, newKey(), "VCB", newBankAccount(), 0).status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(transfer(sender, newKey(), "VCB", newBankAccount(), -5_000).status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(transfer(sender, "short", "VCB", newBankAccount(), 5_000).status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(transfer(sender, newKey(), "LOC", sender.phone(), 5_000).text("code")).isEqualTo("same_account");
    }
}
