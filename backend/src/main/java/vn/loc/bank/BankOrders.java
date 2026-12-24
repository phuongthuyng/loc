package vn.loc.bank;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.bank.BankOrder.Kind;
import vn.loc.bank.BankOrderHandler.Outcome;
import vn.loc.bank.BankOrderHandler.Source;

/** Reads the open orders of every kind. Table names come from {@link Kind}, never from a request. */
@Service
public class BankOrders {

    static final String PROVIDER = "BANK_SIMULATOR";

    public record Found(BankOrderHandler handler, UUID id) {
    }

    private final JdbcClient jdbc;
    private final List<BankOrderHandler> handlers;
    private final BankProperties properties;

    BankOrders(JdbcClient jdbc, List<BankOrderHandler> handlers, BankProperties properties) {
        this.jdbc = jdbc;
        this.handlers = handlers;
        this.properties = properties;
    }

    List<BankOrderHandler> handlers() {
        return handlers;
    }

    @Transactional
    public Outcome apply(BankOrderHandler handler, UUID id, BankReply reply, Source source) {
        Outcome outcome = handler.apply(id, reply, source);
        if (reply.providerRef() != null) {
            jdbc.sql("""
                    INSERT INTO provider_transactions (id, reference_type, reference_id, provider, provider_ref, status)
                    VALUES (:id, :type, :order, :provider, :ref, :status)
                    ON CONFLICT (provider, provider_ref) DO UPDATE SET status = excluded.status, updated_at = now()""")
                    .param("id", UUID.randomUUID()).param("type", handler.kind().name()).param("order", id)
                    .param("provider", PROVIDER).param("ref", reply.providerRef()).param("status", reply.result().name())
                    .update();
        }
        return outcome;
    }

    public Optional<Found> byReference(String reference) {
        for (BankOrderHandler handler : handlers) {
            Optional<UUID> id = jdbc.sql("SELECT id FROM " + handler.kind().table + " WHERE reference = :reference")
                    .param("reference", reference).query(UUID.class).optional();
            if (id.isPresent()) {
                return Optional.of(new Found(handler, id.get()));
            }
        }
        return Optional.empty();
    }

    boolean isProcessing(Kind kind, UUID id) {
        return hasStatus(kind, id, BankOrderHandler.PROCESSING);
    }

    private boolean hasStatus(Kind kind, UUID id, String status) {
        return jdbc.sql("SELECT status FROM " + kind.table + " WHERE id = :id").param("id", id)
                .query(String.class).single().equals(status);
    }

    public Found find(Kind kind, UUID id) {
        return new Found(handlers.stream().filter(h -> h.kind() == kind).findFirst().orElseThrow(), id);
    }

    public boolean exists(Kind kind, UUID id) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM " + kind.table + " WHERE id = :id)").param("id", id)
                .query(Boolean.class).single();
    }

    /** Orders the worker no longer asks about, because the bank has been silent for too long. */
    public List<Found> givenUp() {
        List<Found> found = new ArrayList<>();
        for (BankOrderHandler handler : handlers) {
            jdbc.sql("SELECT id FROM %s WHERE status = 'UNKNOWN' AND %s <= now() - :age * interval '1 millisecond'"
                    .formatted(handler.kind().table, handler.kind().sentAt))
                    .param("age", properties.giveUpAfter().toMillis()).query(UUID.class).list()
                    .forEach(id -> found.add(new Found(handler, id)));
        }
        return found;
    }

    public boolean isUnknown(Found order) {
        return hasStatus(order.handler().kind(), order.id(), BankOrderHandler.UNKNOWN);
    }

    /** False once a final result is known. */
    boolean canBeSentAgain(Found order) {
        return isUnknown(order) || hasStatus(order.handler().kind(), order.id(), BankOrderHandler.RETRYING);
    }

    List<UUID> waitingTooLong(Kind kind, String status, Duration age) {
        return jdbc.sql("SELECT id FROM " + kind.table + """
                 WHERE status = :status AND updated_at < now() - :age * interval '1 millisecond'
                ORDER BY updated_at LIMIT 100""")
                .param("status", status).param("age", age.toMillis()).query(UUID.class).list();
    }

    List<UUID> dueForCheck(Kind kind) {
        return jdbc.sql("""
                SELECT id FROM %s
                WHERE status = 'UNKNOWN' AND next_check_at <= now() AND %s > now() - :age * interval '1 millisecond'
                ORDER BY next_check_at LIMIT 100""".formatted(kind.table, kind.sentAt))
                .param("age", properties.giveUpAfter().toMillis()).query(UUID.class).list();
    }

    /** Plans the next check and tells whether this worker may do the current one. Each wait is twice as long. */
    boolean claimCheck(Kind kind, UUID id) {
        return jdbc.sql("UPDATE " + kind.table + """
                 SET check_count = check_count + 1,
                    next_check_at = now() + least(:first * power(2, least(check_count, 20)), :max) * interval '1 millisecond'
                WHERE id = :id AND status = 'UNKNOWN' AND next_check_at <= now()""")
                .param("first", properties.firstCheckDelay().toMillis()).param("max", properties.maxCheckDelay().toMillis())
                .param("id", id).update() == 1;
    }
}
