package vn.loc;

import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.bank.FakeBank;
import vn.loc.bank.StatementLine;
import vn.loc.billing.FakeBills;
import vn.loc.corebanking.BankAccounts;
import vn.loc.corebanking.BankAccounts.BankAccount;
import vn.loc.kyc.FakeIdentityProvider;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Balance;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.paylater.FakeCreditBureau;
import vn.loc.shared.Crypto;
import vn.loc.shared.Money;
import vn.loc.shared.SecretBox;

/** Runs the whole application over HTTP with a real PostgreSQL and Kafka. Only the bank is replaced. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({FakeBank.class, FakeIdentityProvider.class, FakeBills.class, FakeCreditBureau.class})
@TestPropertySource(properties = {
        "loc.jwt.secret=test-jwt-secret-test-jwt-secret-1234",
        "loc.bank.callback-secret=" + IntegrationTest.CALLBACK_SECRET,
        "loc.transfer.answer-timeout=2s",
        "loc.bank.first-check-delay=200ms",
        "loc.bank.max-check-delay=500ms",
        "loc.worker.outbox-interval=50ms",
        "loc.worker.resolver-interval=100ms",
        "loc.worker.expiry-interval=100ms",
        "loc.worker.webhook-interval=100ms",
        "loc.data-key=test-data-key-test-data-key-test-data",
        "loc.gateway.answer-timeout=2s",
        "loc.wallet.answer-timeout=2s",
        "loc.billing.answer-timeout=2s",
        "loc.gateway.webhook-delays=0s,200ms,200ms",
        "loc.gateway.webhook-timeout=1s",
        "loc.gateway.private-webhooks=true",
        "loc.reconciliation.same-day=true",
        // The tests start these themselves.
        "loc.worker.reconciliation-interval=1h",
        "loc.worker.settlement-interval=1h",
        "loc.worker.savings-interval=1h",
        "loc.worker.card-interval=1h",
        "loc.worker.bill-interval=1h",
        "loc.worker.offer-interval=1h",
        "loc.worker.pay-later-interval=1h",
        "loc.worker.dispute-interval=100ms",
        "management.server.port=0"
})
public abstract class IntegrationTest {

    public static final String CALLBACK_SECRET = "test-callback-secret-test-callback-1";
    protected static final String PIN = "246810";

    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6-bookworm");
    @ServiceConnection
    static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.2.2");

    static {
        // Shared by all test classes and removed by Testcontainers when the JVM ends.
        Startables.deepStart(postgres, kafka).join();
    }

    @LocalServerPort
    private int port;
    @Autowired
    protected Ledger ledger;
    @Autowired
    protected BankAccounts accounts;
    @Autowired
    protected TransactionTemplate transaction;
    @Autowired
    protected JdbcClient jdbc;
    @Autowired
    protected FakeBank bank;
    @Autowired
    protected JsonMapper json;

    @Autowired
    protected SecretBox secrets;

    protected record Customer(String phone, String token, BankAccount account) {
    }

    public record Employee(UUID id, String email, String token) {
    }

    protected record Answer(HttpStatusCode status, JsonNode body) {

        public String text(String field) {
            return body.path(field).asString();
        }
    }

    protected record Tokens(String accessToken, String refreshToken) {
    }

    protected RestTestClient http() {
        return RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    protected RestTestClient http(Customer customer) {
        return http().mutate().defaultHeader("Authorization", "Bearer " + customer.token()).build();
    }

    protected RestTestClient http(Employee employee) {
        return http().mutate().defaultHeader("Authorization", "Bearer " + employee.token()).build();
    }

    /** Signed in already. The sign-in itself has its own test. */
    protected Employee employee(String role) {
        UUID id = UUID.randomUUID();
        String email = id + "@loc.example";
        String token = "loc_staff_" + Crypto.randomToken();
        jdbc.sql("""
                INSERT INTO staff_users (id, email, full_name, role, status, password_hash, totp_secret_encrypted)
                VALUES (:id, :email, 'Nhân viên thử', :role, 'ACTIVE', 'none', 'none')""")
                .param("id", id).param("email", email).param("role", role).update();
        jdbc.sql("""
                INSERT INTO staff_sessions (id, staff_user_id, token_hash, expires_at)
                VALUES (:id, :id, :hash, now() + interval '1 hour')""")
                .param("id", id).param("hash", Crypto.sha256(token)).update();
        return new Employee(id, email, token);
    }

    protected Answer get(RestTestClient client, String url) {
        return call(client, HttpMethod.GET, url, null);
    }

    protected Answer post(RestTestClient client, String url, String body) {
        return call(client, HttpMethod.POST, url, body);
    }

    protected Answer call(RestTestClient client, HttpMethod method, String url, String body) {
        return call(client, method, url, body, newKey());
    }

    protected Answer call(RestTestClient client, HttpMethod method, String url, String body, String key) {
        var request = client.method(method).uri(url).header("Idempotency-Key", key);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        var result = request.exchange().returnResult(String.class);
        String text = result.getResponseBody();
        return new Answer(result.getStatus(), text == null || text.isEmpty() ? json.createObjectNode() : json.readTree(text));
    }

    /** A message of the card network. */
    protected Answer fromCardNetwork(String body) {
        long now = Instant.now().getEpochSecond();
        return call(http().mutate().defaultHeader("X-Timestamp", String.valueOf(now))
                .defaultHeader("X-Signature", Crypto.sign(CALLBACK_SECRET, now, body)).build(),
                HttpMethod.POST, "/api/v1/callbacks/cards", body);
    }

    /** Lets another admin agree to a request. */
    protected Answer approve(Answer request) {
        return post(http(employee("ADMIN")), "/api/v1/staff/approvals/" + request.text("id") + "/approval", "{}");
    }

    protected void putOnStatement(String reference, StatementLine.Direction direction, long amount) {
        bank.putOnStatement(new StatementLine("BNK-" + UUID.randomUUID(), reference, direction, vnd(amount), "VND", OffsetDateTime.now()));
    }

    protected Answer reconcileToday() {
        return post(http(employee("ACCOUNTANT")), "/api/v1/staff/reconciliation-runs",
                "{\"date\": \"" + LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) + "\"}");
    }

    protected static void eventually(Runnable check) {
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(50)).untilAsserted(check::run);
    }

    protected static String newKey() {
        return UUID.randomUUID().toString();
    }

    protected static String newPhone() {
        return "09" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    /** Asks for a code and types it, as the owner of the number. */
    protected String phoneProof(String phone, String purpose) {
        Answer sent = post(http(), "/api/v1/auth/codes", "{\"phone\": \"%s\", \"purpose\": \"%s\"}".formatted(phone, purpose));
        String code = secrets.decrypt(jdbc.sql("SELECT code_encrypted FROM phone_codes WHERE id = :id")
                .param("id", UUID.fromString(sent.text("id"))).query(String.class).single());
        return post(http(), "/api/v1/auth/codes/" + sent.text("id") + "/verification", "{\"code\": \"" + code + "\"}").text("proof");
    }

    protected Tokens register(String phone) {
        return http().post().uri("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"phoneProof": "%s", "fullName": "Nguyễn Minh Anh", "pin": "%s"}""".formatted(phoneProof(phone, "REGISTER"), PIN))
                .exchange().expectStatus().isCreated().expectBody(Tokens.class).returnResult().getResponseBody();
    }

    protected Customer customerWith(long amount) {
        String phone = newPhone();
        Tokens tokens = register(phone);
        BankAccount account = accounts.byNumber(phone).orElseThrow();
        if (amount > 0) {
            Money money = Money.vnd(amount);
            transaction.executeWithoutResult(status -> ledger.post(
                    new Reference(Reference.Type.DEPOSIT, UUID.randomUUID()), "TEST", List.of(
                            Posting.debit(ledger.systemAccount(AccountKind.BANK_RECEIVABLE, Money.VND), money),
                            Posting.credit(account.id(), money))));
        }
        return new Customer(phone, tokens.accessToken(), account);
    }

    protected Balance balance(Customer customer) {
        return ledger.balance(customer.account().id());
    }

    protected static <T> List<T> atOnce(List<Callable<T>> work) throws Exception {
        List<T> results = new ArrayList<>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Future<T> result : executor.invokeAll(work)) {
                results.add(result.get());
            }
        }
        return results;
    }

    protected static BigDecimal vnd(long amount) {
        return BigDecimal.valueOf(amount);
    }
}
