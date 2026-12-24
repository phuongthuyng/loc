package vn.loc.card;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import vn.loc.IntegrationTest;
import vn.loc.ledger.Balance;
import vn.loc.ledger.LedgerCheck;
import vn.loc.shared.Money;

class CardTest extends IntegrationTest {

    @Autowired
    private LedgerCheck check;
    @Autowired
    private CardHoldExpiry expiry;

    private record Plastic(UUID id, String number, String expiry, String code) {
    }

    @Test
    void shopTakesTheMoneyAfterItWasHeld() {
        var customer = customerWith(1_000_000);
        var card = open(customer);

        assertThat(pay(card, "P1" + card.id(), 300_000).body().path("approved").asBoolean()).isTrue();
        assertThat(balance(customer)).isEqualTo(new Balance(Money.vnd(1_000_000), Money.vnd(300_000)));

        assertThat(finish("CAPTURE", "P1" + card.id(), 250_000).status()).isEqualTo(HttpStatus.OK);
        assertThat(balance(customer)).as("the shop took less than it had asked for")
                .isEqualTo(new Balance(Money.vnd(750_000), Money.vnd(0)));
        assertThat(payments(customer, card).get(0).path("status").asString()).isEqualTo("CAPTURED");
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void repeatedMessagesOfTheNetworkCountOnce() {
        var customer = customerWith(1_000_000);
        var card = open(customer);
        String ref = "P2" + card.id();

        pay(card, ref, 300_000);
        assertThat(pay(card, ref, 300_000).body().path("approved").asBoolean()).isTrue();
        assertThat(balance(customer).reserved()).isEqualTo(Money.vnd(300_000));

        finish("CAPTURE", ref, 300_000);
        finish("CAPTURE", ref, 300_000);
        refund(ref, "R2" + card.id(), 100_000);
        refund(ref, "R2" + card.id(), 100_000);
        assertThat(balance(customer)).isEqualTo(new Balance(Money.vnd(800_000), Money.vnd(0)));
    }

    @Test
    void refundsNeverExceedThePayment() throws Exception {
        var customer = customerWith(1_000_000);
        var card = open(customer);
        String ref = "P3" + card.id();
        pay(card, ref, 300_000);
        finish("CAPTURE", ref, 300_000);

        List<Answer> answers = atOnce(IntStream.range(0, 10).<Callable<Answer>>mapToObj(i ->
                () -> refund(ref, i + "R3" + card.id(), 100_000)).toList());

        assertThat(answers).filteredOn(a -> a.status().is2xxSuccessful()).hasSize(3);
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(1_000_000));
    }

    @Test
    void releasedAndForgottenHoldsFreeTheMoney() {
        var customer = customerWith(1_000_000);
        var card = open(customer);
        pay(card, "P4a" + card.id(), 300_000);
        pay(card, "P4b" + card.id(), 200_000);

        finish("RELEASE", "P4a" + card.id(), 0);
        assertThat(balance(customer).reserved()).isEqualTo(Money.vnd(200_000));

        expiry.run();
        assertThat(balance(customer).reserved()).as("too early to expire").isEqualTo(Money.vnd(200_000));
        jdbc.sql("UPDATE card_payments SET created_at = now() - interval '8 days' WHERE network_ref = :ref")
                .param("ref", "P4b" + card.id()).update();
        expiry.run();
        assertThat(balance(customer)).isEqualTo(new Balance(Money.vnd(1_000_000), Money.vnd(0)));
        assertThat(finish("CAPTURE", "P4b" + card.id(), 200_000).text("code")).isEqualTo("card_payment_closed");
    }

    @Test
    void dailyLimitHoldsWhenPaymentsArriveTogether() throws Exception {
        var customer = customerWith(50_000_000);
        var card = open(customer);

        List<Answer> answers = atOnce(IntStream.range(0, 12).<Callable<Answer>>mapToObj(i ->
                () -> pay(card, i + "P5" + card.id(), 3_000_000)).toList());

        assertThat(answers).filteredOn(a -> a.body().path("approved").asBoolean()).as("10 million a day").hasSize(3);
        assertThat(answers).filteredOn(a -> a.text("reason").equals("OVER_DAILY_LIMIT")).hasSize(9);
        assertThat(balance(customer).reserved()).isEqualTo(Money.vnd(9_000_000));
    }

    @Test
    void frozenCancelledAndEmptyCardsAreDeclined() {
        var customer = customerWith(100_000);
        var card = open(customer);
        assertThat(pay(card, "P6a" + card.id(), 200_000).text("reason")).isEqualTo("INSUFFICIENT_FUNDS");

        call(http(customer), HttpMethod.PUT, url(card) + "/freeze", null);
        assertThat(pay(card, "P6b" + card.id(), 10_000).text("reason")).isEqualTo("CARD_NOT_ACTIVE");
        call(http(customer), HttpMethod.DELETE, url(card) + "/freeze", null);
        assertThat(pay(card, "P6c" + card.id(), 10_000).body().path("approved").asBoolean()).isTrue();

        Answer replacement = post(http(customer), url(card) + "/replacement", null);
        assertThat(replacement.text("status")).isEqualTo("ACTIVE");
        assertThat(pay(card, "P6d" + card.id(), 10_000).text("reason")).isEqualTo("CARD_NOT_ACTIVE");
        assertThat(call(http(customer), HttpMethod.DELETE, url(card) + "/freeze", null).text("code")).isEqualTo("card_cancelled");
        assertThat(finish("CAPTURE", "P6c" + card.id(), 10_000).status()).as("approved before the card was lost")
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void guessingTheCodeFreezesTheCard() {
        var customer = customerWith(1_000_000);
        var card = open(customer);
        var guess = new Plastic(card.id(), card.number(), card.expiry(), card.code().equals("000") ? "001" : "000");

        for (int i = 0; i < 5; i++) {
            assertThat(pay(guess, i + "P7" + card.id(), 10_000).text("reason")).isEqualTo("WRONG_DETAILS");
        }

        assertThat(pay(card, "P7" + card.id(), 10_000).text("reason")).isEqualTo("CARD_NOT_ACTIVE");
        assertThat(get(http(customer), url(card) + "/changes").body().get(0).path("action").asString())
                .isEqualTo("FROZEN_AFTER_WRONG_TRIES");
    }

    @Test
    void cashAndLargeShopPaymentsNeedTheCardPin() {
        var customer = customerWith(10_000_000);
        var card = open(customer);
        assertThat(pay(card, "P8a" + card.id(), 500_000, "ATM", null).text("reason")).isEqualTo("WRONG_PIN");

        call(http(customer), HttpMethod.PUT, url(card) + "/pin", "{\"pin\": \"" + PIN + "\", \"cardPin\": \"135791\"}");

        assertThat(pay(card, "P8b" + card.id(), 500_000, "ATM", "135791").body().path("approved").asBoolean()).isTrue();
        assertThat(pay(card, "P8c" + card.id(), 999_000, "STORE", null).body().path("approved").asBoolean()).isTrue();
        assertThat(pay(card, "P8d" + card.id(), 1_000_000, "STORE", null).text("reason")).isEqualTo("WRONG_PIN");
        assertThat(pay(card, "P8e" + card.id(), 1_000_000, "STORE", "135791").body().path("approved").asBoolean()).isTrue();
    }

    @Test
    void onlyLooserRulesNeedThePin() {
        var customer = customerWith(1_000_000);
        var card = open(customer);

        assertThat(rules(customer, card, "ONLINE", false, 10_000_000, null).status()).isEqualTo(HttpStatus.OK);
        assertThat(pay(card, "P9" + card.id(), 10_000).text("reason")).isEqualTo("CHANNEL_OFF");
        assertThat(rules(customer, card, "ONLINE", true, 10_000_000, null).text("code")).isEqualTo("pin_required");
        assertThat(rules(customer, card, "ONLINE", true, 10_000_000, "000000").text("code")).isEqualTo("wrong_pin");
        Answer raised = rules(customer, card, "ONLINE", true, 20_000_000, PIN);

        assertThat(raised.body().path("rules").path("ONLINE").path("dailyLimit").path("amount").asString()).isEqualTo("20000000");
        assertThat(raised.body().path("rules").path("ATM").path("dailyLimit").path("amount").asString()).isEqualTo("5000000");
        assertThat(get(http(customer), url(card) + "/changes").body().get(0).path("detail").asString())
                .isEqualTo("ONLINE: off -> 20000000");
    }

    @Test
    void theNumberIsOnlyShownWithThePinAndNeverStoredInTheOpen() {
        var customer = customerWith(0);
        var stranger = customerWith(0);
        var card = open(customer);

        assertThat(card.number()).startsWith("0000").hasSize(16);
        assertThat(CardSecrets.checkDigit(card.number().substring(0, 15))).isEqualTo(card.number().charAt(15) - '0');
        assertThat(jdbc.sql("SELECT cards::text FROM cards WHERE id = :id").param("id", card.id()).query(String.class).single())
                .doesNotContain(card.number());
        assertThat(get(http(customer), "/api/v1/cards").body().toString()).doesNotContain(card.number());
        assertThat(post(http(customer), url(card) + "/secrets", "{\"pin\": \"000000\"}").text("code")).isEqualTo("wrong_pin");
        assertThat(post(http(stranger), url(card) + "/secrets", "{\"pin\": \"" + PIN + "\"}").text("code"))
                .isEqualTo("card_not_found");
    }

    @Test
    void aCustomerHasAtMostFiveCards() throws Exception {
        var customer = customerWith(0);

        List<Answer> answers = atOnce(IntStream.range(0, 8).<Callable<Answer>>mapToObj(i -> () -> openCard(customer)).toList());

        assertThat(answers).filteredOn(a -> a.status() == HttpStatus.CREATED).hasSize(5);
        assertThat(answers).filteredOn(a -> a.text("code").equals("too_many_cards")).hasSize(3);
    }

    @Test
    void messagesWithoutAValidSignatureOrContentAreRefused() {
        assertThat(call(http().mutate().defaultHeader("X-Timestamp", "1").defaultHeader("X-Signature", "x").build(),
                HttpMethod.POST, "/api/v1/callbacks/cards", "{}").text("code")).isEqualTo("invalid_signature");
        assertThat(fromCardNetwork("{\"type\": \"AUTHORIZE\", \"networkRef\": \"P11\"}").text("code")).isEqualTo("invalid_message");
        assertThat(finish("CAPTURE", "never-seen", 1_000).text("code")).isEqualTo("card_payment_not_found");
        assertThat(pay(new Plastic(null, "0000000000000000", "01/30", "123"), "P12", 1_000).text("reason"))
                .isEqualTo("CARD_NOT_FOUND");
    }

    private Answer openCard(Customer customer) {
        return post(http(customer), "/api/v1/cards", "{\"pin\": \"" + PIN + "\"}");
    }

    private Plastic open(Customer customer) {
        UUID id = UUID.fromString(openCard(customer).text("id"));
        Answer secrets = post(http(customer), "/api/v1/cards/" + id + "/secrets", "{\"pin\": \"" + PIN + "\"}");
        return new Plastic(id, secrets.text("number"), secrets.text("expiry"), secrets.text("securityCode"));
    }

    private Answer pay(Plastic card, String ref, long amount) {
        return pay(card, ref, amount, "ONLINE", null);
    }

    private Answer pay(Plastic card, String ref, long amount, String channel, String cardPin) {
        return fromCardNetwork("""
                {"type": "AUTHORIZE", "networkRef": "%s", "cardNumber": "%s", "expiry": "%s", "securityCode": "%s", "cardPin": %s,
                 "channel": "%s", "merchantName": "WinMart", "categoryCode": "5411", "amount": %d, "currency": "VND"}"""
                .formatted(ref, card.number(), card.expiry(), card.code(), cardPin == null ? null : "\"" + cardPin + "\"", channel,
                        amount));
    }

    private Answer finish(String type, String ref, long amount) {
        return fromCardNetwork("""
                {"type": "%s", "networkRef": "%s", "amount": %s, "currency": "VND"}"""
                .formatted(type, ref, amount == 0 ? null : amount));
    }

    private Answer refund(String ref, String refundRef, long amount) {
        return fromCardNetwork("""
                {"type": "REFUND", "networkRef": "%s", "refundRef": "%s", "amount": %d, "currency": "VND"}"""
                .formatted(ref, refundRef, amount));
    }

    private Answer rules(Customer customer, Plastic card, String channel, boolean enabled, long limit, String pin) {
        return call(http(customer), HttpMethod.PUT, url(card) + "/rules", """
                {"rules": {"%s": {"enabled": %s, "dailyLimit": %d}}, "pin": %s}"""
                .formatted(channel, enabled, limit, pin == null ? null : "\"" + pin + "\""));
    }

    private JsonNode payments(Customer customer, Plastic card) {
        return get(http(customer), url(card) + "/payments").body();
    }

    private static String url(Plastic card) {
        return "/api/v1/cards/" + card.id();
    }
}
