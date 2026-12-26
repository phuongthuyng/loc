package vn.loc.backoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import vn.loc.IntegrationTest;

class BackofficeTest extends IntegrationTest {

    @Test
    void listHidesThePhoneAndOpeningACustomerIsLogged() {
        var customer = customerWith(300_000);
        var support = employee("SUPPORT");

        JsonNode found = get(http(support), "/api/v1/staff/customers?query=" + customer.phone()).body();
        assertThat(found).hasSize(1);
        assertThat(found.toString()).doesNotContain(customer.phone());

        String id = found.path(0).path("id").asString();
        JsonNode profile = get(http(support), "/api/v1/staff/customers/" + id).body().path("customer");
        assertThat(profile.path("phone").asString()).isEqualTo(customer.phone());
        assertThat(profile.path("balance").decimalValue()).isEqualByComparingTo("300000");
        assertThat(get(http(support), "/api/v1/staff/customers/" + id).body().path("balances")).hasSize(4);
        assertThat(get(http(support), "/api/v1/staff/customers?filter=UNVERIFIED&query=" + customer.phone()).body()).hasSize(1);
        assertThat(get(http(support), "/api/v1/staff/customers?filter=LOCKED&query=" + customer.phone()).body()).isEmpty();
        assertThat(jdbc.sql("SELECT DISTINCT target_id FROM audit_logs WHERE actor_id = :id AND action = 'CUSTOMER_VIEWED'")
                .param("id", support.id()).query(String.class).list()).containsExactly(id);
    }

    @Test
    void journalOfTheDayIsBalancedAndNamesTheTransfer() {
        String reference = transfer(customerWith(500_000), customerWith(0), 120_000);

        JsonNode day = get(http(employee("ACCOUNTANT")), "/api/v1/staff/journal?limit=500").body();

        assertThat(day.path("debit").decimalValue()).isEqualByComparingTo(day.path("credit").decimalValue());
        List<JsonNode> entries = stream(day.path("entries")).filter(e -> e.path("reference").asString().equals(reference)).toList();
        assertThat(entries).hasSize(1);
        assertThat(entries.getFirst().path("lines")).hasSize(2);
    }

    @Test
    void transfersCanBeListedByStatusAndCustomer() {
        var sender = customerWith(500_000);
        String reference = transfer(sender, customerWith(0), 50_000);
        String list = "/api/v1/staff/transfers?userId=" + sender.account().userId();
        var support = employee("SUPPORT");

        assertThat(get(http(support), list).body().path(0).path("reference").asString()).isEqualTo(reference);
        assertThat(get(http(support), list + "&status=SUCCEEDED,REVERSED").body()).hasSize(1);
        assertThat(get(http(support), list + "&status=UNKNOWN").body()).isEmpty();
    }

    @Test
    void overviewShowsOnlyWorkTheRoleCanDo() {
        post(http(customerWith(0)), "/api/v1/merchants", "{\"name\": \"Gốm Bát Nhỏ\"}");
        transfer(customerWith(500_000), customerWith(0), 50_000);

        assertThat(tasks("APPLICATION_REVIEWER")).contains("MERCHANT_REVIEW").isSubsetOf("CUSTOMER_REVIEW", "MERCHANT_REVIEW");
        assertThat(tasks("SUPPORT")).isEmpty();

        JsonNode transfers = get(http(employee("SUPPORT")), "/api/v1/staff/overview").body().path("transfers");
        assertThat(transfers.path("today").asInt()).isPositive()
                .isEqualTo(stream(transfers.path("perTwoHours")).mapToInt(JsonNode::asInt).sum());
    }

    @Test
    void ledgerAndCustomersNeedThePermission() {
        assertThat(get(http(employee("SUPPORT")), "/api/v1/staff/journal").status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(get(http(employee("APPLICATION_REVIEWER")), "/api/v1/staff/customers").status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(get(http(employee("APPLICATION_REVIEWER")), "/api/v1/staff/transfers").status()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    private List<String> tasks(String role) {
        return stream(get(http(employee(role)), "/api/v1/staff/overview").body().path("waiting"))
                .map(waiting -> waiting.path("task").asString()).toList();
    }

    private String transfer(Customer from, Customer to, long amount) {
        return post(http(from), "/api/v1/transfers", """
                {"toBank": "LOC", "toAccountNo": "%s", "toName": "NGUYEN MINH ANH", "amount": %d, "pin": "%s"}"""
                .formatted(to.phone(), amount, PIN)).text("reference");
    }

    private static Stream<JsonNode> stream(JsonNode list) {
        return StreamSupport.stream(list.spliterator(), false);
    }
}
