package vn.loc.bank;

import java.math.BigDecimal;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;

/** Stands between a shop and Lộc: asks whether a card may pay, and later takes the money or lets it go. */
@Component
class CardNetwork {

    private static final Logger log = LoggerFactory.getLogger(CardNetwork.class);
    private static final int MAX_TRIES = 3;

    record Message(String type, String networkRef, String refundRef, String cardNumber, String expiry, String securityCode,
            String cardPin, String channel, String merchantName, String categoryCode, BigDecimal amount, String currency) {

        static Message later(String type, String networkRef, String refundRef, BigDecimal amount) {
            return new Message(type, networkRef, refundRef, null, null, null, null, null, null, null, amount, "VND");
        }
    }

    record Answer(boolean approved, String reason) {
    }

    private final RestClient http;
    private final BankProperties properties;
    private final JsonMapper json;

    CardNetwork(RestClient.Builder builder, BankProperties properties, JsonMapper json) {
        this.http = builder.build();
        this.properties = properties;
        this.json = json;
    }

    Answer send(Message message) {
        String body = json.writeValueAsString(message);
        long timestamp = Instant.now().getEpochSecond();
        return http.post().uri(properties.cardUrl()).contentType(MediaType.APPLICATION_JSON)
                .header("X-Timestamp", String.valueOf(timestamp))
                .header("X-Signature", CallbackSender.sign(properties.callbackSecret(), timestamp, body))
                .body(body).retrieve().body(Answer.class);
    }

    void sendLater(Message message) {
        Thread.startVirtualThread(() -> {
            for (int attempt = 1; attempt <= MAX_TRIES; attempt++) {
                if (!CallbackSender.pause(properties.callbackDelay().multipliedBy(attempt))) {
                    return;
                }
                try {
                    send(message);
                    return;
                } catch (RestClientException e) {
                    log.warn("{} of card payment {} failed: {}", message.type(), message.networkRef(), e.toString());
                }
            }
        });
    }
}
