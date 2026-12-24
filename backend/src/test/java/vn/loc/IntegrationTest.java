package vn.loc;

import java.math.BigDecimal;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import vn.loc.bank.FakeBank;
import vn.loc.corebanking.BankAccounts;
import vn.loc.corebanking.BankAccounts.BankAccount;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Balance;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.shared.Money;

/** Runs the whole application over HTTP with a real PostgreSQL and Kafka. Only the bank is replaced. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FakeBank.class)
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
        "loc.gateway.data-key=test-data-key-test-data-key-test-data",
        "loc.gateway.answer-timeout=2s",
        "loc.gateway.webhook-delays=0s,200ms,200ms",
        "loc.gateway.webhook-timeout=1s",
        "loc.gateway.private-webhooks=true",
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

    protected record Customer(String phone, String token, BankAccount account) {
    }

    protected record Tokens(String accessToken, String refreshToken) {
    }

    protected RestTestClient http() {
        return RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    protected RestTestClient http(Customer customer) {
        return http().mutate().defaultHeader("Authorization", "Bearer " + customer.token()).build();
    }

    protected static String newPhone() {
        return "09" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    protected Tokens register(String phone) {
        return http().post().uri("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"phone": "%s", "fullName": "Nguyễn Minh Anh", "pin": "%s"}""".formatted(phone, PIN))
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
