package vn.loc.finance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.MissingNode;
import vn.loc.IntegrationTest;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

class FinanceTest extends IntegrationTest {

    private static final String MONTH = "/api/v1/finance/months/" + YearMonth.now(Vietnam.ZONE);

    @Autowired
    private Entries entries;

    @Test
    void cardPaymentIsSortedByTheKindOfShopAndRoundedUp() {
        var customer = customerWith(1_000_000);
        post(http(customer), "/api/v1/jars", "{\"name\": \"Tiền lẻ\", \"target\": 1000000, \"roundUp\": true}");

        String ref = payByCard(customer, "HIGHLANDS COFFEE", "5814", 59_000);

        eventually(() -> assertThat(spent(customer, "FOOD")).isEqualTo("59000"));
        eventually(() -> assertThat(get(http(customer), "/api/v1/jars").body().get(0).path("balance").path("amount").asString())
                .isEqualTo("1000"));
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(940_000));

        refund(ref, "a", 20_000);
        eventually(() -> assertThat(spent(customer, "FOOD")).as("a refund lowers it").isEqualTo("39000"));
        refund(ref, "b", 39_000);
        eventually(() -> assertThat(entryList(customer)).as("nothing was spent in the end").isEmpty());
    }

    @Test
    void transferToAPersonIsNotSpendingUntilTheCustomerSaysSo() {
        var sender = customerWith(1_000_000);
        var receiver = customerWith(0);
        transfer(sender, receiver.phone(), "LOC", "x", 200_000);
        eventually(() -> assertThat(month(sender).path("transfers").path("amount").asString()).isEqualTo("200000"));
        assertThat(month(sender).path("spent").path("amount").asString()).isEqualTo("0");
        eventually(() -> assertThat(month(receiver).path("income").path("amount").asString()).isEqualTo("200000"));

        String entry = entryList(sender).get(0).path("id").asString();
        String url = "/api/v1/finance/entries/" + entry + "/category";
        assertThat(call(http(receiver), HttpMethod.PUT, url, "{\"category\": \"FOOD\"}").text("code")).isEqualTo("entry_not_found");
        call(http(sender), HttpMethod.PUT, url, "{\"category\": \"FOOD\", \"remember\": true}");
        assertThat(spent(sender, "FOOD")).isEqualTo("200000");

        transfer(sender, receiver.phone(), "LOC", "x", 50_000);
        eventually(() -> assertThat(spent(sender, "FOOD")).as("the choice is remembered").isEqualTo("250000"));
        String income = entryList(receiver).get(0).path("id").asString();
        assertThat(call(http(receiver), HttpMethod.PUT, "/api/v1/finance/entries/" + income + "/category",
                "{\"category\": \"FOOD\"}").text("code")).isEqualTo("entry_is_income");
    }

    @Test
    void aSecondLookKeepsTheChosenCategory() {
        var sender = customerWith(1_000_000);
        var receiver = customerWith(0);
        UUID transfer = UUID.fromString(transfer(sender, receiver.phone(), "LOC", "x", 200_000).text("id"));
        eventually(() -> assertThat(entryList(sender)).hasSize(1));
        call(http(sender), HttpMethod.PUT, "/api/v1/finance/entries/" + entryList(sender).get(0).path("id").asString() + "/category",
                "{\"category\": \"BILLS\"}");

        entries.transferChanged(transfer);

        assertThat(entryList(sender)).hasSize(1);
        assertThat(spent(sender, "BILLS")).isEqualTo("200000");
    }

    @Test
    void budgetWarnsBeforeItIsUsedUp() {
        var customer = customerWith(10_000_000);
        Answer empty = call(http(customer), HttpMethod.PUT, "/api/v1/finance/budget",
                "{\"categories\": {\"FOOD\": 2500000, \"SHOPPING\": 2000000, \"BILLS\": 1000000}}");
        assertThat(empty.body().path("budget").path("amount").asString()).isEqualTo("5500000");

        payByCard(customer, "Quán Mộc", "5812", 2_000_000);
        payByCard(customer, "WinMart", "5411", 1_450_000);
        payByCard(customer, "EVN HCMC", "4900", 1_000_100);

        eventually(() -> assertThat(entryList(customer)).hasSize(3));
        JsonNode month = month(customer);
        assertThat(state(month, "FOOD")).isEqualTo("NEAR");
        assertThat(state(month, "SHOPPING")).isEqualTo("OK");
        assertThat(state(month, "BILLS")).isEqualTo("OVER");
        assertThat(month.path("left").path("amount").asString()).isEqualTo("1049900");
        assertThat(month.path("history").size()).isEqualTo(6);
        assertThat(month.path("history").get(5).path("spent").path("amount").asString()).isEqualTo("4450100");
        assertThat(call(http(customer), HttpMethod.PUT, "/api/v1/finance/budget", "{\"categories\": {\"CASH\": 1000}}").text("code"))
                .isEqualTo("category_has_no_budget");
    }

    @Test
    void aNewBudgetLeavesPastMonthsAlone() {
        var customer = customerWith(0);
        UUID plan = UUID.randomUUID();
        jdbc.sql("INSERT INTO budget_plans (id, user_id, month) VALUES (:id, :user, :month)").param("id", plan)
                .param("user", customer.account().userId()).param("month", YearMonth.now(Vietnam.ZONE).minusMonths(2).atDay(1)).update();
        jdbc.sql("INSERT INTO budget_lines (plan_id, category, amount) VALUES (:id, 'FOOD', 1000000)").param("id", plan).update();
        assertThat(month(customer).path("budget").path("amount").asString()).isEqualTo("1000000");

        call(http(customer), HttpMethod.PUT, "/api/v1/finance/budget", "{\"categories\": {}}");

        assertThat(month(customer).path("budget").isNull()).isTrue();
        assertThat(get(http(customer), "/api/v1/finance/months/" + YearMonth.now(Vietnam.ZONE).minusMonths(1)).body()
                .path("budget").path("amount").asString()).isEqualTo("1000000");
    }

    @Test
    void monthsOutOfRangeAreRefused() {
        assertThat(get(http(customerWith(0)), "/api/v1/finance/months/0001-01").text("code")).isEqualTo("month_out_of_range");
    }

    @Test
    void knownNamesAreRecognised() {
        assertThat(Categories.byName("Điện lực TP.HCM")).contains(Category.BILLS);
        assertThat(Categories.byName("CONG TY CP GRAB")).contains(Category.TRANSPORT);
        assertThat(Categories.byName("Nguyễn Thị Phở")).contains(Category.FOOD);
        assertThat(Categories.byName("NGUYEN PHONG")).isEmpty();
        assertThat(Categories.byCode("5411")).isEqualTo(Category.SHOPPING);
        assertThat(Categories.byCode("9999")).isEqualTo(Category.OTHER);
    }

    private Answer transfer(Customer from, String to, String bankCode, String name, long amount) {
        return post(http(from), "/api/v1/transfers", """
                {"toBank": "%s", "toAccountNo": "%s", "toName": "%s", "amount": "%d", "pin": "%s"}"""
                .formatted(bankCode, to, name, amount, PIN));
    }

    private String payByCard(Customer customer, String shop, String code, long amount) {
        String card = post(http(customer), "/api/v1/cards", "{\"pin\": \"" + PIN + "\"}").text("id");
        Answer secrets = post(http(customer), "/api/v1/cards/" + card + "/secrets", "{\"pin\": \"" + PIN + "\"}");
        String ref = newKey();
        assertThat(fromCardNetwork("""
                {"type": "AUTHORIZE", "networkRef": "%s", "cardNumber": "%s", "expiry": "%s", "securityCode": "%s",
                 "channel": "ONLINE", "merchantName": "%s", "categoryCode": "%s", "amount": %d, "currency": "VND"}"""
                .formatted(ref, secrets.text("number"), secrets.text("expiry"), secrets.text("securityCode"), shop, code, amount))
                .body().path("approved").asBoolean()).isTrue();
        fromCardNetwork("{\"type\": \"CAPTURE\", \"networkRef\": \"%s\", \"amount\": %d, \"currency\": \"VND\"}".formatted(ref, amount));
        return ref;
    }

    private void refund(String ref, String refundRef, long amount) {
        fromCardNetwork("""
                {"type": "REFUND", "networkRef": "%s", "refundRef": "%s", "amount": %d, "currency": "VND"}"""
                .formatted(ref, refundRef + ref, amount));
    }

    private JsonNode month(Customer customer) {
        return get(http(customer), MONTH).body();
    }

    private List<JsonNode> entryList(Customer customer) {
        return get(http(customer), MONTH + "/entries").body().valueStream().toList();
    }

    private String spent(Customer customer, String category) {
        return line(month(customer), category).path("spent").path("amount").asString();
    }

    private static String state(JsonNode month, String category) {
        return line(month, category).path("state").asString();
    }

    private static JsonNode line(JsonNode month, String category) {
        return month.path("categories").valueStream().filter(l -> l.path("category").asString().equals(category)).findFirst()
                .orElse(MissingNode.getInstance());
    }
}
