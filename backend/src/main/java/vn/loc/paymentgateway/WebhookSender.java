package vn.loc.paymentgateway;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.loc.paymentgateway.Webhooks.Outgoing;
import vn.loc.shared.Crypto;
import vn.loc.shared.SecretBox;

/** Each shop has its own thread and its own queue, so a slow shop only delays itself. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class WebhookSender {

    static final String SIGNATURE_HEADER = "Loc-Signature";
    private static final Logger log = LoggerFactory.getLogger(WebhookSender.class);

    private final Webhooks webhooks;
    private final WebhookUrls urls;
    private final SecretBox secrets;
    private final Duration timeout;
    private final HttpClient http;
    private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

    WebhookSender(Webhooks webhooks, WebhookUrls urls, SecretBox secrets, GatewayProperties properties) {
        this.webhooks = webhooks;
        this.urls = urls;
        this.secrets = secrets;
        this.timeout = properties.webhookTimeout();
        // A redirect could lead into the private network, so it counts as a failure.
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @Scheduled(fixedDelayString = "${loc.worker.webhook-interval}")
    void run() {
        webhooks.dropOld();
        webhooks.endpointsWithWork().stream().filter(webhooks::claim)
                .forEach(endpointId -> threads.execute(() -> sendAll(endpointId)));
    }

    @PreDestroy
    void stop() {
        threads.shutdownNow();
    }

    private void sendAll(UUID endpointId) {
        try {
            Optional<Outgoing> message = webhooks.next(endpointId);
            while (message.isPresent()) {
                send(message.get());
                message = webhooks.next(endpointId);
            }
            webhooks.release(endpointId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            log.error("Webhook queue {} stopped, it continues when its claim ends", endpointId, e);
        }
    }

    private void send(Outgoing message) throws InterruptedException {
        long start = System.nanoTime();
        Integer code = null;
        String error = null;
        if (urls.isAllowed(message.url())) {
            // The timeout covers the whole answer, so a shop cannot hold the connection open by answering slowly.
            CompletableFuture<HttpResponse<Void>> answer = http.sendAsync(request(message), BodyHandlers.discarding());
            try {
                code = answer.get(timeout.toMillis(), TimeUnit.MILLISECONDS).statusCode();
            } catch (TimeoutException e) {
                answer.cancel(true);
                error = "TIMEOUT";
            } catch (ExecutionException e) {
                error = "CONNECTION_FAILED";
            }
        } else {
            error = "ADDRESS_NOT_ALLOWED";
        }
        webhooks.record(message, code, error, Duration.ofNanos(System.nanoTime() - start));
    }

    private HttpRequest request(Outgoing message) {
        long timestamp = Instant.now().getEpochSecond();
        String signature = Crypto.sign(secrets.decrypt(message.secretEncrypted()), timestamp, message.body());
        return HttpRequest.newBuilder(URI.create(message.url()))
                .header("Content-Type", "application/json")
                .header(SIGNATURE_HEADER, "t=" + timestamp + ",v1=" + signature)
                .POST(HttpRequest.BodyPublishers.ofString(message.body())).build();
    }
}
