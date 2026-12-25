package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import vn.loc.shared.Crypto;

class WebhookTest extends GatewayTest {

    private record Received(String signature, String body) {
    }

    private final List<Received> received = new CopyOnWriteArrayList<>();
    private volatile int answer = 200;
    private volatile long delay;
    private HttpServer server;

    @BeforeEach
    void startShopServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            received.add(new Received(exchange.getRequestHeaders().getFirst(WebhookSender.SIGNATURE_HEADER), body));
            sleep(delay);
            exchange.sendResponseHeaders(answer, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopShopServer() {
        server.stop(0);
    }

    @Test
    void paymentAndRefundAreReportedWithAValidSignature() {
        var shop = shop();
        String secret = turnOn(shop).text("secret");
        String paid = paidOrder(shop, 630_000);
        callback(refund(shop, paid, 100_000).text("reference"), "SUCCEEDED", 100_000);

        eventually(() -> assertThat(received).hasSize(2));

        assertThat(received).extracting(Received::body).anySatisfy(body -> assertThat(body)
                .contains("\"event\":\"payment.succeeded\"", "\"paymentId\":\"" + paid + "\"", "\"amount\":630000"));
        assertThat(received).extracting(Received::body).anySatisfy(body -> assertThat(body)
                .contains("\"event\":\"refund.succeeded\"", "\"amount\":100000"));
        for (Received message : received) {
            String[] parts = message.signature().split(",");
            long timestamp = Long.parseLong(parts[0].substring("t=".length()));
            assertThat(parts[1]).isEqualTo("v1=" + Crypto.sign(secret, timestamp, message.body()));
        }
    }

    @Test
    void failedDeliveryIsRepeatedUntilItIsExhaustedAndCanBeSentByHand() {
        var shop = shop();
        turnOn(shop);
        answer = 500;
        paidOrder(shop, 50_000);
        eventually(() -> assertThat(message(shop).path("status").asString()).isEqualTo("EXHAUSTED"));
        assertThat(get(http(employee("SUPPORT")), "/api/v1/staff/merchants/failed-webhooks").body().toString())
                .contains(message(shop).path("id").asString());
        assertThat(received).hasSize(3);
        assertThat(received).extracting(Received::body).as("same content each time").containsOnly(received.getFirst().body());
        assertThat(message(shop).path("deliveries").path(0).path("responseCode").asInt()).isEqualTo(500);

        answer = 200;
        String resend = webhookOf(shop) + "/messages/" + message(shop).path("id").asString() + "/resend";
        assertThat(call(http(shop.owner()), HttpMethod.POST, resend, null).status()).isEqualTo(HttpStatus.ACCEPTED);

        eventually(() -> assertThat(message(shop).path("status").asString()).isEqualTo("DELIVERED"));
        assertThat(call(http(shop.owner()), HttpMethod.POST, resend, null).status()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void slowAnswerCountsAsFailure() {
        var shop = shop();
        turnOn(shop);
        delay = 3_000;
        call(http(shop.owner()), HttpMethod.POST, webhookOf(shop) + "/test", null);

        eventually(() -> assertThat(message(shop).path("deliveries").path(0).path("error").asString()).isEqualTo("TIMEOUT"));
    }

    @Test
    void messagesWaitWhileTheAddressIsOffAndThenArriveInOrder() {
        var shop = shop();
        save(shop, false);
        List<String> orders = List.of(paidOrder(shop, 11_000), paidOrder(shop, 12_000), paidOrder(shop, 13_000));
        eventually(() -> assertThat(messages(shop).size()).isEqualTo(3));
        List<String> planned = List.of(2, 1, 0).stream().map(i -> messages(shop).path(i).path("id").asString().replace("-", "")).toList();
        assertThat(received).isEmpty();

        save(shop, true);

        eventually(() -> assertThat(received).hasSize(3));
        for (int i = 0; i < planned.size(); i++) {
            assertThat(received.get(i).body()).contains("evt_" + planned.get(i));
        }
        assertThat(orders).allSatisfy(id -> assertThat(received).anySatisfy(r -> assertThat(r.body()).contains(id)));
    }

    @Test
    void addressThatFailsForDaysIsTurnedOff() {
        var shop = shop();
        turnOn(shop);
        answer = 500;
        jdbc.sql("UPDATE webhook_endpoints SET failing_since = now() - interval '4 days' WHERE merchant_id = :id")
                .param("id", shop.id()).update();
        paidOrder(shop, 50_000);

        eventually(() -> assertThat(call(http(shop.owner()), HttpMethod.GET, webhookOf(shop), null).body()
                .path("enabled").asBoolean()).isFalse());
        assertThat(received).hasSize(1);
        assertThat(message(shop).path("status").asString()).isEqualTo("RETRYING");
    }

    @Test
    void expiredOrderIsReportedAsFailed() {
        var shop = shop();
        turnOn(shop);
        String id = request(shop, newKey(), 50_000).text("id");
        jdbc.sql("UPDATE payments SET expires_at = now() WHERE id = :id").param("id", PublicId.PAYMENT.parse(id)).update();

        eventually(() -> assertThat(received).singleElement().satisfies(message ->
                assertThat(message.body()).contains("payment.failed", "EXPIRED", id)));
    }

    @ParameterizedTest
    @CsvSource({
            "8.8.8.8, true", "2606:4700::1111, true", "127.0.0.1, false", "10.1.2.3, false", "172.16.0.1, false",
            "192.168.1.1, false", "169.254.169.254, false", "100.64.0.1, false", "0.0.0.0, false", "::1, false",
            "fd00::1, false", "fe80::1, false", "::ffff:10.0.0.1, false", "2002:7f00:1::, false"})
    void onlyPublicAddressesAreCalled(String address, boolean allowed) throws Exception {
        assertThat(WebhookUrls.isPublic(InetAddress.getByName(address))).isEqualTo(allowed);
    }

    private Answer turnOn(Shop shop) {
        return save(shop, true);
    }

    private Answer save(Shop shop, boolean enabled) {
        Answer saved = call(http(shop.owner()), HttpMethod.PUT, webhookOf(shop), """
                {"url": "http://localhost:%d/hook", "enabled": %s}""".formatted(server.getAddress().getPort(), enabled));
        assertThat(saved.status()).isEqualTo(HttpStatus.OK);
        return saved;
    }

    private JsonNode messages(Shop shop) {
        return call(http(shop.owner()), HttpMethod.GET, webhookOf(shop) + "/messages", null).body();
    }

    private JsonNode message(Shop shop) {
        return messages(shop).path(0);
    }

    private static String webhookOf(Shop shop) {
        return "/api/v1/merchants/" + shop.id() + "/webhook";
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
