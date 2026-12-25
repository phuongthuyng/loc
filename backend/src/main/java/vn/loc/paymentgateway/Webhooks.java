package vn.loc.paymentgateway;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.SecretBox;

/** The webhook address of each shop, the messages waiting for it and the log of every try. */
@Service
class Webhooks {

    static final String TEST_EVENT = "webhook.test";
    private static final Logger log = LoggerFactory.getLogger(Webhooks.class);

    enum MessageStatus {
        PENDING, RETRYING, DELIVERED, EXHAUSTED
    }

    /** @param secret only present in the answer that created the address */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record EndpointView(String url, boolean enabled, OffsetDateTime failingSince, String secret) {
    }

    record MessageView(UUID id, String event, String body, MessageStatus status, OffsetDateTime createdAt,
            OffsetDateTime nextAttemptAt, List<Delivery> deliveries) {
    }

    record Delivery(int attemptNo, Integer responseCode, String error, int durationMs, OffsetDateTime createdAt) {
    }

    /** @param error with the response code, what went wrong at the last try */
    record FailedMessage(UUID id, UUID merchantId, String merchantName, String url, String event, MessageStatus status,
            int attemptCount, OffsetDateTime nextAttemptAt, OffsetDateTime createdAt, Integer responseCode, String error) {
    }

    record Outgoing(UUID id, UUID endpointId, String body, int attemptCount, String url, String secretEncrypted) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record Body(String event, String eventId, String orderId, String paymentId, String refundId,
            String settlementId, BigDecimal amount, String currency, String status) {
    }

    private record Endpoint(UUID id, String url, String status, OffsetDateTime failingSince) {

        EndpointView view(String secret) {
            return new EndpointView(url, "ACTIVE".equals(status), failingSince, secret);
        }
    }

    private record MessageRow(UUID id, String eventType, String body, MessageStatus status, OffsetDateTime createdAt,
            OffsetDateTime nextAttemptAt) {
    }

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final SecretBox secrets;
    private final WebhookUrls urls;
    private final GatewayProperties properties;

    Webhooks(JdbcClient jdbc, JsonMapper json, SecretBox secrets, WebhookUrls urls, GatewayProperties properties) {
        this.jdbc = jdbc;
        this.json = json;
        this.secrets = secrets;
        this.urls = urls;
        this.properties = properties;
    }

    @Transactional
    public EndpointView save(UUID merchantId, String url, boolean enabled) {
        if (!urls.isAllowed(url)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "webhook_url_invalid", "Use a public https address");
        }
        String secret = "loc_whsec_" + Crypto.randomToken();
        boolean created = jdbc.sql("""
                INSERT INTO webhook_endpoints (id, merchant_id, url, secret_encrypted, status)
                VALUES (:id, :merchant, :url, :secret, :status) ON CONFLICT (merchant_id) DO NOTHING""")
                .param("id", UUID.randomUUID()).param("merchant", merchantId).param("url", url)
                .param("secret", secrets.encrypt(secret)).param("status", status(enabled)).update() == 1;
        if (!created) {
            jdbc.sql("""
                    UPDATE webhook_endpoints SET url = :url, status = :status, failing_since = NULL
                    WHERE merchant_id = :merchant""")
                    .param("url", url).param("status", status(enabled)).param("merchant", merchantId).update();
            // Whatever was waiting goes out now, oldest first.
            jdbc.sql("""
                    UPDATE webhook_messages SET next_attempt_at = now()
                    WHERE status IN ('PENDING', 'RETRYING') AND endpoint_id = :endpoint""")
                    .param("endpoint", endpoint(merchantId).id()).update();
        }
        return endpoint(merchantId).view(created ? secret : null);
    }

    EndpointView get(UUID merchantId) {
        return endpoint(merchantId).view(null);
    }

    void plan(UUID eventId, String eventType, GatewayEvents.Payload p) {
        find(p.merchantId()).ifPresent(endpoint -> insert(eventId, endpoint.id(), new Body(eventType, publicId(eventId),
                p.orderId(), p.paymentId(), p.refundId(), p.settlementId(), p.amount(), p.currency(), p.status())));
    }

    UUID planTest(UUID merchantId) {
        UUID id = UUID.randomUUID();
        insert(id, endpoint(merchantId).id(), new Body(TEST_EVENT, publicId(id), null, null, null, null, null, null, null));
        return id;
    }

    /** Sends a message once more. If that fails too, it is exhausted again. */
    void resend(UUID merchantId, UUID messageId) {
        int changed = jdbc.sql("""
                UPDATE webhook_messages SET status = 'RETRYING', next_attempt_at = now()
                WHERE id = :id AND endpoint_id = :endpoint AND status <> 'DELIVERED'
                    AND created_at > now() - :keep * interval '1 millisecond'""")
                .param("id", messageId).param("endpoint", endpoint(merchantId).id())
                .param("keep", properties.webhookKeepFor().toMillis()).update();
        if (changed == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "webhook_not_resendable", "The message was delivered or is too old");
        }
    }

    List<MessageView> latest(UUID merchantId, int limit) {
        return jdbc.sql("""
                SELECT id, event_type, body, status, created_at, next_attempt_at FROM webhook_messages
                WHERE endpoint_id = :endpoint ORDER BY seq DESC LIMIT :limit""")
                .param("endpoint", endpoint(merchantId).id()).param("limit", limit).query(MessageRow.class).list().stream()
                .map(m -> new MessageView(m.id(), m.eventType(), m.body(), m.status(), m.createdAt(), m.nextAttemptAt(), jdbc.sql("""
                        SELECT attempt_no, response_code, error, duration_ms, created_at FROM webhook_deliveries
                        WHERE message_id = :id ORDER BY attempt_no""").param("id", m.id()).query(Delivery.class).list()))
                .toList();
    }

    List<FailedMessage> failed(int limit) {
        return jdbc.sql("""
                SELECT m.id, s.id AS merchant_id, s.name AS merchant_name, e.url, m.event_type AS event, m.status, m.attempt_count,
                    m.next_attempt_at, m.created_at, d.response_code, d.error
                FROM webhook_messages m JOIN webhook_endpoints e ON e.id = m.endpoint_id JOIN merchants s ON s.id = e.merchant_id
                LEFT JOIN webhook_deliveries d ON d.message_id = m.id AND d.attempt_no = m.attempt_count
                WHERE m.status IN ('RETRYING', 'EXHAUSTED') ORDER BY m.seq DESC LIMIT :limit""")
                .param("limit", limit).query(FailedMessage.class).list();
    }

    void dropOld() {
        jdbc.sql("""
                UPDATE webhook_messages SET status = 'EXHAUSTED'
                WHERE status IN ('PENDING', 'RETRYING') AND created_at <= now() - :keep * interval '1 millisecond'""")
                .param("keep", properties.webhookKeepFor().toMillis()).update();
    }

    List<UUID> endpointsWithWork() {
        return jdbc.sql("""
                SELECT e.id FROM webhook_endpoints e
                WHERE e.status = 'ACTIVE' AND e.busy_until <= now() AND EXISTS (
                    SELECT 1 FROM webhook_messages m WHERE m.endpoint_id = e.id
                        AND m.status IN ('PENDING', 'RETRYING') AND m.next_attempt_at <= now())
                LIMIT 200""").query(UUID.class).list();
    }

    boolean claim(UUID endpointId) {
        return jdbc.sql("""
                UPDATE webhook_endpoints SET busy_until = now() + :lease * interval '1 millisecond'
                WHERE id = :id AND busy_until <= now()""")
                .param("lease", lease().toMillis()).param("id", endpointId).update() == 1;
    }

    void release(UUID endpointId) {
        jdbc.sql("UPDATE webhook_endpoints SET busy_until = now() WHERE id = :id").param("id", endpointId).update();
    }

    /** The oldest message that is due. Also extends the claim, so a long queue does not outlive it. */
    @Transactional
    public Optional<Outgoing> next(UUID endpointId) {
        jdbc.sql("UPDATE webhook_endpoints SET busy_until = now() + :lease * interval '1 millisecond' WHERE id = :id")
                .param("lease", lease().toMillis()).param("id", endpointId).update();
        return jdbc.sql("""
                SELECT m.id, m.endpoint_id, m.body, m.attempt_count, e.url, e.secret_encrypted
                FROM webhook_messages m JOIN webhook_endpoints e ON e.id = m.endpoint_id
                WHERE e.id = :id AND e.status = 'ACTIVE' AND m.status IN ('PENDING', 'RETRYING') AND m.next_attempt_at <= now()
                ORDER BY m.seq LIMIT 1""").param("id", endpointId).query(Outgoing.class).optional();
    }

    @Transactional
    public void record(Outgoing message, Integer responseCode, String error, Duration duration) {
        int attemptNo = message.attemptCount() + 1;
        jdbc.sql("""
                INSERT INTO webhook_deliveries (id, message_id, attempt_no, response_code, error, duration_ms)
                VALUES (:id, :message, :no, :code, :error, :duration)""")
                .param("id", UUID.randomUUID()).param("message", message.id()).param("no", attemptNo)
                .param("code", responseCode).param("error", error).param("duration", duration.toMillis()).update();
        boolean delivered = responseCode != null && responseCode == HttpStatus.OK.value();
        List<Duration> delays = properties.webhookDelays();
        boolean more = !delivered && attemptNo < delays.size();
        jdbc.sql("""
                UPDATE webhook_messages SET status = :status, attempt_count = :no,
                    next_attempt_at = now() + :delay * interval '1 millisecond'
                WHERE id = :id""")
                .param("status", (delivered ? MessageStatus.DELIVERED : more ? MessageStatus.RETRYING : MessageStatus.EXHAUSTED).name())
                .param("no", attemptNo).param("delay", more ? delays.get(attemptNo).toMillis() : 0)
                .param("id", message.id()).update();
        if (delivered) {
            jdbc.sql("UPDATE webhook_endpoints SET failing_since = NULL WHERE id = :id AND failing_since IS NOT NULL")
                    .param("id", message.endpointId()).update();
        } else {
            markFailing(message.endpointId());
        }
    }

    private void markFailing(UUID endpointId) {
        jdbc.sql("UPDATE webhook_endpoints SET failing_since = coalesce(failing_since, now()) WHERE id = :id")
                .param("id", endpointId).update();
        int disabled = jdbc.sql("""
                UPDATE webhook_endpoints SET status = 'DISABLED'
                WHERE id = :id AND status = 'ACTIVE' AND failing_since <= now() - :limit * interval '1 millisecond'""")
                .param("id", endpointId).param("limit", properties.webhookDisableAfter().toMillis()).update();
        if (disabled == 1) {
            log.warn("Webhook endpoint {} failed for {} and was turned off", endpointId, properties.webhookDisableAfter());
        }
    }

    private void insert(UUID id, UUID endpointId, Body body) {
        jdbc.sql("""
                INSERT INTO webhook_messages (id, endpoint_id, event_type, body, status)
                VALUES (:id, :endpoint, :type, :body, 'PENDING') ON CONFLICT (id) DO NOTHING""")
                .param("id", id).param("endpoint", endpointId).param("type", body.event())
                .param("body", json.writeValueAsString(body)).update();
    }

    private Endpoint endpoint(UUID merchantId) {
        return find(merchantId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "webhook_not_found", "This shop has no webhook address"));
    }

    private Optional<Endpoint> find(UUID merchantId) {
        return jdbc.sql("SELECT id, url, status, failing_since FROM webhook_endpoints WHERE merchant_id = :merchant")
                .param("merchant", merchantId).query(Endpoint.class).optional();
    }

    private Duration lease() {
        return properties.webhookTimeout().plusSeconds(30);
    }

    private static String status(boolean enabled) {
        return enabled ? "ACTIVE" : "DISABLED";
    }

    private static String publicId(UUID eventId) {
        return "evt_" + eventId.toString().replace("-", "");
    }
}
