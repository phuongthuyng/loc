package vn.loc.dispute;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import vn.loc.IntegrationTest;
import vn.loc.shared.Money;

class DisputeTest extends IntegrationTest {

    @Test
    void moneyComesBackAfterASecondPersonAgrees() {
        var sender = customerWith(500_000);
        var receiver = customerWith(0);
        String transfer = transfer(sender, receiver, 200_000);
        String dispute = open(sender, transfer).text("id");
        var operator = employee("OPERATIONS");
        post(http(operator), staffUrl(dispute, "assignment"), null);
        var seen = get(http(operator), "/api/v1/staff/disputes/" + dispute).body().path("dispute");
        assertThat(seen.path("userName").asString()).isEqualTo("Nguyễn Minh Anh");
        assertThat(seen.path("amount").decimalValue()).isEqualByComparingTo("200000");
        assertThat(seen.path("internal").asBoolean()).isTrue();

        Answer proposal = post(http(operator), staffUrl(dispute, "reversal"), "{\"text\": \"Người nhận đồng ý trả\"}");
        assertThat(statusOf(sender, dispute)).isEqualTo("WAITING_APPROVAL");
        assertThat(balance(sender).ledger()).isEqualTo(Money.vnd(300_000));

        assertThat(approve(proposal).status()).isEqualTo(HttpStatus.OK);

        assertThat(balance(sender).ledger()).isEqualTo(Money.vnd(500_000));
        assertThat(balance(receiver).ledger()).isEqualTo(Money.vnd(0));
        assertThat(get(http(sender), "/api/v1/disputes/" + dispute).text("outcome")).isEqualTo("REVERSED");
        assertThat(get(http(sender), "/api/v1/transfers/" + transfer).text("status")).isEqualTo("REVERSED");
    }

    @Test
    void nothingIsReversedWhenTheReceiverHasSpentTheMoney() {
        var sender = customerWith(500_000);
        var receiver = customerWith(0);
        String dispute = open(sender, transfer(sender, receiver, 200_000)).text("id");
        transfer(receiver, customerWith(0), 150_000);
        var operator = employee("OPERATIONS");
        post(http(operator), staffUrl(dispute, "assignment"), null);
        Answer proposal = post(http(operator), staffUrl(dispute, "reversal"), "{\"text\": \"Chuyển nhầm\"}");

        assertThat(approve(proposal).text("code")).isEqualTo("receiver_insufficient");

        assertThat(balance(sender).ledger()).isEqualTo(Money.vnd(300_000));
        assertThat(balance(receiver).ledger()).isEqualTo(Money.vnd(50_000));
        assertThat(statusOf(sender, dispute)).isEqualTo("WAITING_APPROVAL");
    }

    @Test
    void customerSendsEvidenceAndDisagreesOnce() {
        var sender = customerWith(500_000);
        String dispute = open(sender, transfer(sender, customerWith(0), 100_000)).text("id");
        var operator = employee("OPERATIONS");
        post(http(operator), staffUrl(dispute, "assignment"), null);
        post(http(operator), staffUrl(dispute, "evidence-request"), "{\"text\": \"Gửi tin nhắn với người nhận\"}");
        assertThat(statusOf(sender, dispute)).isEqualTo("EVIDENCE_REQUIRED");

        reply(sender, dispute);
        assertThat(statusOf(sender, dispute)).isEqualTo("UNDER_REVIEW");
        post(http(operator), staffUrl(dispute, "rejection"), "{\"text\": \"Đúng người nhận\"}");
        assertThat(statusOf(sender, dispute)).isEqualTo("RESOLVED");
        reply(sender, dispute);
        assertThat(statusOf(sender, dispute)).isEqualTo("UNDER_REVIEW");
    }

    @Test
    void answerNobodyDisagreedWithIsClosed() {
        var sender = customerWith(500_000);
        String dispute = open(sender, transfer(sender, customerWith(0), 100_000)).text("id");
        var operator = employee("OPERATIONS");
        post(http(operator), staffUrl(dispute, "assignment"), null);
        post(http(operator), staffUrl(dispute, "rejection"), "{\"text\": \"Đúng người nhận\"}");

        jdbc.sql("UPDATE disputes SET due_at = now() WHERE id = :id::uuid").param("id", dispute).update();

        eventually(() -> assertThat(statusOf(sender, dispute)).isEqualTo("CLOSED"));
    }

    @Test
    void onlyTheSenderMayAskAndOnlyOnceAtATime() {
        var sender = customerWith(500_000);
        var receiver = customerWith(0);
        String transfer = transfer(sender, receiver, 100_000);

        assertThat(open(receiver, transfer).text("code")).isEqualTo("transfer_not_found");
        String dispute = open(sender, transfer).text("id");
        assertThat(open(sender, transfer).text("code")).isEqualTo("dispute_open");
        assertThat(get(http(receiver), "/api/v1/disputes/" + dispute).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(get(http(employee("SUPPORT")), "/api/v1/staff/disputes/" + dispute).status()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    private String transfer(Customer from, Customer to, long amount) {
        return post(http(from), "/api/v1/transfers", """
                {"toBank": "LOC", "toAccountNo": "%s", "toName": "NGUYEN MINH ANH", "amount": %d, "pin": "%s"}"""
                .formatted(to.phone(), amount, PIN)).text("id");
    }

    private Answer open(Customer customer, String transfer) {
        return post(http(customer), "/api/v1/disputes",
                "{\"transferId\": \"" + transfer + "\", \"reason\": \"WRONG_RECEIVER\", \"text\": \"Tôi chuyển nhầm người\"}");
    }

    private void reply(Customer customer, String dispute) {
        post(http(customer), "/api/v1/disputes/" + dispute + "/messages", "{\"text\": \"Đây là tin nhắn\"}");
    }

    private String statusOf(Customer customer, String dispute) {
        return get(http(customer), "/api/v1/disputes/" + dispute).text("status");
    }

    private static String staffUrl(String dispute, String action) {
        return "/api/v1/staff/disputes/" + dispute + "/" + action;
    }
}
