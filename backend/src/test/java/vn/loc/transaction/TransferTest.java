package vn.loc.transaction;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.util.UUID;
import vn.loc.IntegrationTest;
import vn.loc.bank.FakeBank;

/** Shared steps for the transfer tests. */
abstract class TransferTest extends IntegrationTest {

    record Answer(HttpStatusCode status, JsonNode body) {

        String text(String field) {
            return body.path(field).asString(null);
        }

        UUID id() {
            return UUID.fromString(text("id"));
        }
    }

    @Autowired
    protected JsonMapper json;
    @Autowired
    protected FakeBank bank;

    protected Answer transfer(Customer from, String key, String toBank, String toAccount, long amount) {
        return transfer(from, key, toBank, toAccount, amount, PIN);
    }

    protected Answer transfer(Customer from, String key, String toBank, String toAccount, long amount, String pin) {
        var result = http(from).post().uri("/api/v1/transfers").header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"toBank": "%s", "toAccountNo": "%s", "toName": "TRAN VAN B", "amount": "%d", "pin": "%s"}"""
                        .formatted(toBank, toAccount, amount, pin))
                .exchange().expectBody(String.class).returnResult();
        return new Answer(result.getStatus(), json.readTree(result.getResponseBody()));
    }

    protected String statusOf(UUID id) {
        return jdbc.sql("SELECT status FROM transactions WHERE id = :id").param("id", id).query(String.class).single();
    }

    protected int entriesOf(UUID id) {
        return jdbc.sql("SELECT count(*) FROM journal_entries WHERE reference_id = :id").param("id", id)
                .query(Integer.class).single();
    }

    protected static String newKey() {
        return UUID.randomUUID().toString();
    }

    /** Unique per call, so tests that share the fake bank do not affect each other. */
    protected static String newBankAccount() {
        return newPhone() + "77";
    }
}
