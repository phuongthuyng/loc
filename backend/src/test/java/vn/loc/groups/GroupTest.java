package vn.loc.groups;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.IntegrationTest;

class GroupTest extends IntegrationTest {

    private static final JsonMapper JSON = new JsonMapper();

    @Test
    void splitsAnExpenseAndPaysTheDebtThroughLoc() {
        Customer host = customerWith(0);
        Customer friend = customerWith(1_000_000);
        Answer group = create(host, List.of(Map.of("phone", friend.phone()), Map.of("name", "Lan Phương")));
        String id = group.text("id");

        Answer spent = expense(host, group, "Lẩu gà lá é", 900_000, me(group));
        assertThat(spent.body().path("net").path("amount").asLong()).isEqualTo(600_000);
        assertThat(spent.body().path("debts").size()).isEqualTo(2);
        eventually(() -> assertThat(news(friend)).contains("phần của bạn 300.000đ"));

        Answer seen = get(http(friend), "/api/v1/groups/" + id);
        String owed = seen.body().path("debts").valueStream().filter(d -> d.path("from").asString().equals(me(seen))).findFirst().orElseThrow()
                .path("to").asString();
        assertThat(pay(friend, id, owed, 299_999).text("code")).isEqualTo("debt_changed");
        Answer paid = pay(friend, id, owed, 300_000);
        assertThat(paid.status()).isEqualTo(HttpStatus.CREATED);
        assertThat(paid.body().path("left").path("amount").asLong()).isZero();
        assertThat(balance(friend).available().amount()).isEqualByComparingTo(vnd(700_000));
        assertThat(balance(host).available().amount()).isEqualByComparingTo(vnd(300_000));
        assertThat(get(http(friend), "/api/v1/group-payments/" + paid.text("id")).status()).isEqualTo(HttpStatus.OK);
        assertThat(get(http(host), "/api/v1/group-payments/" + paid.text("id")).status()).isEqualTo(HttpStatus.NOT_FOUND);
        eventually(() -> assertThat(news(host)).contains("trả bạn 300.000đ"));

        Answer settled = post(http(host), "/api/v1/groups/" + id + "/received-all", Map.of());
        assertThat(settled.body().path("net").path("amount").asLong()).isZero();
        assertThat(settled.text("settledAt")).isNotBlank();
    }

    @Test
    void paysADebtOnlyOnce() throws Exception {
        Customer host = customerWith(0);
        Customer friend = customerWith(1_000_000);
        Answer group = create(host, List.of(Map.of("phone", friend.phone())));
        expense(host, group, "Khách sạn", 400_000, me(group));
        String id = group.text("id");
        Callable<Answer> pay = () -> pay(friend, id, me(group), 200_000);

        var answers = atOnce(Collections.nCopies(4, pay));

        assertThat(answers).filteredOn(a -> a.status().equals(HttpStatus.CREATED)).hasSize(1);
        assertThat(balance(friend).available().amount()).isEqualByComparingTo(vnd(800_000));
    }

    @Test
    void countsCashAfterTheOtherPersonConfirmed() {
        Customer host = customerWith(0);
        Customer friend = customerWith(0);
        Answer group = create(host, List.of(Map.of("phone", friend.phone())));
        String path = "/api/v1/groups/" + group.text("id");
        expense(host, group, "Vé tham quan", 200_000, me(group));
        Map<String, Object> cash = Map.of("to", me(group), "amount", 100_000);

        Answer reported = post(http(friend), path + "/cash", cash);
        String waiting = reported.body().path("debts").path(0).path("waitingPaymentId").asString();
        assertThat(post(http(friend), path + "/cash", cash).text("code")).isEqualTo("cash_waiting");
        assertThat(post(http(friend), path + "/cash/" + waiting + "/answer", Map.of("received", true)).text("code")).isEqualTo("cash_not_waiting");
        assertThat(net(host, path)).isEqualTo(100_000);

        post(http(host), path + "/cash/" + waiting + "/answer", Map.of("received", false));
        assertThat(net(host, path)).isEqualTo(100_000);
        waiting = post(http(friend), path + "/cash", cash).body().path("debts").path(0).path("waitingPaymentId").asString();
        post(http(host), path + "/cash/" + waiting + "/answer", Map.of("received", true));
        assertThat(net(host, path)).isZero();
    }

    @Test
    void remindsAPersonOnceADay() {
        Customer host = customerWith(0);
        Customer friend = customerWith(0);
        Answer group = create(host, List.of(Map.of("phone", friend.phone()), Map.of("name", "Phương")));
        expense(host, group, "Thuê xe máy", 300_000, me(group));
        String path = "/api/v1/groups/" + group.text("id") + "/reminders";

        assertThat(post(http(host), path, Map.of()).body().path("names").size()).isEqualTo(1);
        assertThat(post(http(host), path, Map.of()).body().path("names").size()).isZero();
        eventually(() -> assertThat(news(friend)).contains("nhắc bạn trả 100.000đ"));
    }

    @Test
    void showsTheGroupByLinkAndLetsAPersonTakeTheirPlace() {
        Customer host = customerWith(0);
        Customer guest = customerWith(0);
        Answer group = create(host, List.of(Map.of("name", "Minh Anh")));
        expense(host, group, "Trà sữa", 120_000, me(group));
        String link = "/api/v1/group-invites/" + group.text("inviteCode");

        Answer open = get(http(), link);
        assertThat(open.body().path("expenses").path(0).path("title").asString()).isEqualTo("Trà sữa");
        assertThat(open.body().toString()).doesNotContain(host.phone());
        String place = open.body().path("members").valueStream().filter(m -> !m.path("usesLoc").asBoolean()).findFirst().orElseThrow()
                .path("id").asString();
        Answer joined = post(http(guest), link + "/members", Map.of("memberId", place));
        assertThat(joined.body().path("net").path("amount").asLong()).isEqualTo(-60_000);
        assertThat(get(http(customerWith(0)), "/api/v1/groups/" + group.text("id")).status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void refusesSharesThatDoNotAddUp() {
        Customer host = customerWith(0);
        Answer group = create(host, List.of(Map.of("name", "Phương")));
        Answer answer = post(http(host), "/api/v1/groups/" + group.text("id") + "/expenses", Map.of("title", "Bún bò", "amount", 100_000,
                "paidBy", me(group), "shares", List.of(Map.of("memberId", me(group), "amount", 99_999))));
        assertThat(answer.text("code")).isEqualTo("shares_differ");
    }

    private Answer post(RestTestClient client, String url, Map<String, ?> body) {
        return post(client, url, JSON.writeValueAsString(body));
    }

    private Answer create(Customer host, List<Map<String, String>> people) {
        Answer group = post(http(host), "/api/v1/groups", Map.of("name", "Đà Lạt", "people", people));
        assertThat(group.status()).isEqualTo(HttpStatus.CREATED);
        return group;
    }

    private Answer expense(Customer customer, Answer group, String title, long amount, String paidBy) {
        List<String> everybody = group.body().path("members").valueStream().map(m -> m.path("id").asString()).toList();
        Answer answer = post(http(customer), "/api/v1/groups/" + group.text("id") + "/expenses",
                Map.of("title", title, "amount", amount, "paidBy", paidBy, "among", everybody));
        assertThat(answer.status()).isEqualTo(HttpStatus.CREATED);
        return answer;
    }

    private Answer pay(Customer customer, String groupId, String to, long amount) {
        return post(http(customer), "/api/v1/groups/" + groupId + "/payments", Map.of("to", to, "amount", amount, "source", "ACCOUNT", "pin", PIN));
    }

    private long net(Customer customer, String path) {
        return get(http(customer), path).body().path("net").path("amount").asLong();
    }

    private String news(Customer customer) {
        return get(http(customer), "/api/v1/notifications").body().toString();
    }

    private static String me(Answer group) {
        return group.body().path("members").valueStream().filter(m -> m.path("me").asBoolean()).findFirst().orElseThrow().path("id").asString();
    }
}
