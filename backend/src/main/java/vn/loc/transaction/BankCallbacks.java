package vn.loc.transaction;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.shared.ApiException;
import vn.loc.transaction.BankReply.Result;

@Service
class BankCallbacks {

    private static final Logger log = LoggerFactory.getLogger(BankCallbacks.class);
    private static final Duration MAX_CLOCK_DIFFERENCE = Duration.ofMinutes(5);

    record Event(String eventId, String reference, String providerRef, String status, BigDecimal amount, String currency,
            String failureCode) {
    }

    private final TransactionStore transactions;
    private final BankResults results;
    private final BankProperties properties;
    private final JdbcClient jdbc;
    private final JsonMapper json;

    BankCallbacks(TransactionStore transactions, BankResults results, BankProperties properties, JdbcClient jdbc,
            JsonMapper json) {
        this.transactions = transactions;
        this.results = results;
        this.properties = properties;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional
    public void receive(long timestamp, String signature, String body) {
        checkSignature(timestamp, signature, body);
        Event event = parse(body);
        Optional<UUID> transactionId = transactions.idOf(event.reference());
        int inserted = jdbc.sql("""
                INSERT INTO provider_events (id, source, event_id, transaction_id, payload)
                VALUES (:id, :source, :event, :transaction, :payload) ON CONFLICT (source, event_id) DO NOTHING""")
                .param("id", UUID.randomUUID()).param("source", BankResults.PROVIDER).param("event", event.eventId())
                .param("transaction", transactionId.orElse(null)).param("payload", body).update();
        if (inserted == 0) {
            log.info("Bank event {} was already handled", event.eventId());
            return;
        }
        String outcome = transactionId.map(id -> handle(id, event)).orElse("UNKNOWN_REFERENCE");
        jdbc.sql("UPDATE provider_events SET outcome = :outcome WHERE source = :source AND event_id = :event")
                .param("outcome", outcome).param("source", BankResults.PROVIDER).param("event", event.eventId()).update();
    }

    private String handle(UUID transactionId, Event event) {
        var money = transactions.find(transactionId).orElseThrow().money();
        if (event.amount().compareTo(money.amount()) != 0 || !money.currency().equals(event.currency())) {
            log.error("Bank event {} reports {} {} for {}, which was sent as {} {}", event.eventId(), event.amount(),
                    event.currency(), event.reference(), money.amount(), money.currency());
            return "AMOUNT_MISMATCH";
        }
        Result result = "SUCCEEDED".equals(event.status()) ? Result.SUCCEEDED : Result.REJECTED;
        return results.apply(transactionId, new BankReply(result, event.providerRef(), event.failureCode()), "BANK_CALLBACK")
                .name();
    }

    private Event parse(String body) {
        try {
            Event event = json.readValue(body, Event.class);
            boolean complete = event.eventId() != null && event.reference() != null && event.amount() != null
                    && ("SUCCEEDED".equals(event.status()) || "REJECTED".equals(event.status()));
            if (complete) {
                return event;
            }
        } catch (JacksonException e) {
            log.warn("Bank sent an unreadable event: {}", e.getOriginalMessage());
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EVENT", "The event is not complete");
    }

    private void checkSignature(long timestamp, String signature, String body) {
        String expected = sign(properties.callbackSecret(), timestamp, body);
        boolean same = MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
        if (!same || Duration.between(Instant.ofEpochSecond(timestamp), Instant.now()).abs().compareTo(MAX_CLOCK_DIFFERENCE) > 0) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE", "The signature is wrong or too old");
        }
    }

    static String sign(String secret, long timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
