package vn.loc.bank;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.bank.BankOrderHandler.Source;
import vn.loc.bank.BankReply.Result;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;

@Service
class BankCallbacks {

    private static final Logger log = LoggerFactory.getLogger(BankCallbacks.class);
    private static final Duration MAX_CLOCK_DIFFERENCE = Duration.ofMinutes(5);

    record Event(String eventId, String reference, String providerRef, String status, BigDecimal amount, String currency,
            String failureCode) {
    }

    private final BankOrders orders;
    private final BankProperties properties;
    private final JdbcClient jdbc;
    private final JsonMapper json;

    BankCallbacks(BankOrders orders, BankProperties properties, JdbcClient jdbc,
            JsonMapper json) {
        this.orders = orders;
        this.properties = properties;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional
    public void receive(long timestamp, String signature, String body) {
        checkSignature(timestamp, signature, body);
        Event event = parse(body);
        int inserted = jdbc.sql("""
                INSERT INTO provider_events (id, source, event_id, reference, payload)
                VALUES (:id, :source, :event, :reference, :payload) ON CONFLICT (source, event_id) DO NOTHING""")
                .param("id", UUID.randomUUID()).param("source", BankOrders.PROVIDER).param("event", event.eventId())
                .param("reference", event.reference()).param("payload", body).update();
        if (inserted == 0) {
            log.info("Bank event {} was already handled", event.eventId());
            return;
        }
        String outcome = orders.byReference(event.reference()).map(order -> handle(order, event)).orElse("UNKNOWN_REFERENCE");
        jdbc.sql("UPDATE provider_events SET outcome = :outcome WHERE source = :source AND event_id = :event")
                .param("outcome", outcome).param("source", BankOrders.PROVIDER).param("event", event.eventId()).update();
    }

    private String handle(BankOrders.Found order, Event event) {
        var money = order.handler().order(order.id()).money();
        if (event.amount().compareTo(money.amount()) != 0 || !money.currency().equals(event.currency())) {
            log.error("Bank event {} reports {} {} for {}, which was sent as {} {}", event.eventId(), event.amount(),
                    event.currency(), event.reference(), money.amount(), money.currency());
            return "AMOUNT_MISMATCH";
        }
        Result result = "SUCCEEDED".equals(event.status()) ? Result.SUCCEEDED : Result.REJECTED;
        return orders.apply(order.handler(), order.id(),
                new BankReply(result, event.providerRef(), event.failureCode()), Source.BANK_CALLBACK).name();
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
        throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_event", "The event is not complete");
    }

    private void checkSignature(long timestamp, String signature, String body) {
        Duration difference = Duration.between(Instant.ofEpochSecond(timestamp), Instant.now()).abs();
        if (!Crypto.sameText(Crypto.sign(properties.callbackSecret(), timestamp, body), signature)
                || difference.compareTo(MAX_CLOCK_DIFFERENCE) > 0) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "invalid_signature", "The signature is wrong or too old");
        }
    }
}
