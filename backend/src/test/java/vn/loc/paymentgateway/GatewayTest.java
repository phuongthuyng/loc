package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.IntegrationTest;
import vn.loc.bank.FakeBank;
import vn.loc.ledger.Balance;
import vn.loc.shared.Crypto;
import vn.loc.shared.Money;

abstract class GatewayTest extends IntegrationTest {

    @Autowired
    protected FakeBank bank;
    @Autowired
    protected Merchants merchants;
    @Autowired
    private JsonMapper json;

    /** An approved shop, its owner and one API key. */
    protected record Shop(UUID id, Customer owner, String key) {
    }

    protected record Answer(HttpStatusCode status, JsonNode body) {

        String text(String field) {
            return body.path(field).asString();
        }
    }

    protected Shop shop() {
        var owner = customerWith(0);
        UUID id = merchants.apply(owner.account().userId(),
                new Merchants.Application("Tiệm Cà Phê Mộc", null, "0318000215", "Nguyễn Minh Anh")).id();
        merchants.setStatus(id, Merchants.Status.ACTIVE, null);
        Answer key = call(http(owner), HttpMethod.POST, "/api/v1/merchants/" + id + "/api-keys", "{\"pin\": \"" + PIN + "\"}");
        return new Shop(id, owner, key.text("key"));
    }

    protected RestTestClient http(Shop shop) {
        return http().mutate().defaultHeader("Authorization", "Bearer " + shop.key()).build();
    }

    /** A member acting through the merchant portal. */
    protected RestTestClient portal(Customer member, Shop shop) {
        return http(member).mutate().defaultHeader(MerchantAccess.MERCHANT_HEADER, shop.id().toString()).build();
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

    protected Answer request(Shop shop, String orderId, long amount) {
        return request(http(shop), orderId, amount, newKey());
    }

    protected Answer request(RestTestClient client, String orderId, long amount, String key) {
        return call(client, HttpMethod.POST, "/api/v1/payment-requests", """
                {"orderId": "%s", "amount": %d, "currency": "VND"}""".formatted(orderId, amount), key);
    }

    protected Answer payByQr(String paymentId) {
        return call(http(), HttpMethod.POST, "/api/v1/payments/" + paymentId + "/attempts", "{\"method\": \"VIETQR\"}");
    }

    protected Answer payFrom(Customer payer, String paymentId) {
        return call(http(payer), HttpMethod.POST, "/api/v1/payments/" + paymentId + "/attempts",
                "{\"method\": \"LOC\", \"pin\": \"" + PIN + "\"}");
    }

    /** A payment that a bank customer has paid by QR code. */
    protected String paidOrder(Shop shop, long amount) {
        String id = request(shop, newKey(), amount).text("id");
        callback(payByQr(id).text("reference"), "SUCCEEDED", amount);
        assertThat(payment(shop, id).text("status")).isEqualTo("SUCCEEDED");
        return id;
    }

    protected Answer payment(Shop shop, String id) {
        return call(http(shop), HttpMethod.GET, "/api/v1/payment-requests/" + id, null);
    }

    protected Answer refund(Shop shop, String paymentId, long amount) {
        return refund(http(shop), paymentId, amount, newKey());
    }

    protected Answer refund(RestTestClient client, String paymentId, long amount, String key) {
        return call(client, HttpMethod.POST, "/api/v1/refunds", """
                {"paymentId": "%s", "amount": %d, "reason": "Khách trả hàng"}""".formatted(paymentId, amount), key);
    }

    protected String refundStatus(Shop shop, String id) {
        return call(http(shop), HttpMethod.GET, "/api/v1/refunds/" + id, null).text("status");
    }

    protected void callback(String reference, String status, long amount) {
        String body = """
                {"eventId": "%s", "reference": "%s", "providerRef": "BNK-%s", "status": "%s", "amount": %d, "currency": "VND"}"""
                .formatted(UUID.randomUUID(), reference, reference, status, amount);
        long now = Instant.now().getEpochSecond();
        http().post().uri("/api/v1/callbacks/bank").contentType(MediaType.APPLICATION_JSON)
                .header("X-Timestamp", String.valueOf(now)).header("X-Signature", Crypto.sign(CALLBACK_SECRET, now, body))
                .body(body).exchange().expectStatus().isNoContent();
    }

    protected String outcomeOf(String reference) {
        return jdbc.sql("SELECT outcome FROM provider_events WHERE reference = :ref ORDER BY received_at DESC LIMIT 1")
                .param("ref", reference).query(String.class).single();
    }

    protected Balance wallet(Shop shop) {
        return ledger.balance(merchants.get(shop.id()).walletAccountId());
    }

    protected void assertWallet(Shop shop, long ledgerAmount, long reserved) {
        assertThat(wallet(shop).ledger()).isEqualTo(Money.vnd(ledgerAmount));
        assertThat(wallet(shop).reserved()).isEqualTo(Money.vnd(reserved));
    }

    protected static void eventually(Runnable check) {
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(50)).untilAsserted(check::run);
    }

    /** The fake bank recognises collections and refunds by amount, so each test needs its own. */
    protected static long newAmount() {
        return ThreadLocalRandom.current().nextLong(100_000, 100_000_000) * 1_000;
    }

    protected static String newKey() {
        return UUID.randomUUID().toString();
    }
}
