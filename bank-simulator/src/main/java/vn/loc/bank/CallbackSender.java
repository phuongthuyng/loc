package vn.loc.bank;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.bank.OrderController.Processed;

@Component
class CallbackSender {

    private static final Logger log = LoggerFactory.getLogger(CallbackSender.class);
    private static final int MAX_TRIES = 3;

    record Event(String eventId, String reference, String providerRef, String status, BigDecimal amount, String currency,
            String failureCode) {
    }

    private final RestClient http;
    private final BankProperties properties;
    private final JsonMapper json;

    CallbackSender(RestClient.Builder builder, BankProperties properties, JsonMapper json) {
        this.http = builder.build();
        this.properties = properties;
        this.json = json;
    }

    void sendLater(Processed processed, int copies) {
        var order = processed.order();
        String body = json.writeValueAsString(new Event("evt_" + UUID.randomUUID(), order.reference(), processed.providerRef(),
                processed.status(), order.amount(), order.currency(), processed.failureCode()));
        Thread.startVirtualThread(() -> {
            for (int i = 0; i < copies; i++) {
                if (!pause(properties.callbackDelay()) || !send(body)) {
                    return;
                }
            }
        });
    }

    private boolean send(String body) {
        for (int attempt = 1; attempt <= MAX_TRIES; attempt++) {
            long timestamp = Instant.now().getEpochSecond();
            try {
                http.post().uri(properties.callbackUrl()).contentType(MediaType.APPLICATION_JSON)
                        .header("X-Timestamp", String.valueOf(timestamp))
                        .header("X-Signature", sign(properties.callbackSecret(), timestamp, body))
                        .body(body).retrieve().toBodilessEntity();
                return true;
            } catch (RestClientException e) {
                log.warn("Callback attempt {} failed: {}", attempt, e.toString());
                if (!pause(properties.callbackDelay().multipliedBy(attempt))) {
                    return false;
                }
            }
        }
        return false;
    }

    private static boolean pause(Duration time) {
        try {
            Thread.sleep(time);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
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
