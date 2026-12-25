package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

class MerchantAccessTest extends GatewayTest {

    @Test
    void everyRoleCanOnlyDoItsOwnWork() {
        var shop = shop();
        String paid = paidOrder(shop, 500_000);

        assertRole(shop, paid, MerchantRole.MANAGER, HttpStatus.CREATED, HttpStatus.ACCEPTED);
        assertRole(shop, paid, MerchantRole.STAFF, HttpStatus.CREATED, HttpStatus.FORBIDDEN);
        assertRole(shop, paid, MerchantRole.ACCOUNTANT, HttpStatus.FORBIDDEN, HttpStatus.FORBIDDEN);
    }

    private void assertRole(Shop shop, String paid, MerchantRole role, HttpStatus onCreate, HttpStatus onRefund) {
        var member = customerWith(0);
        merchants.invite(shop.id(), shop.owner().account().userId(), member.phone(), role);
        var portal = portal(member, shop);

        assertThat(call(portal, HttpMethod.GET, "/api/v1/payment-requests/" + paid, null).status()).isEqualTo(HttpStatus.OK);
        assertThat(request(portal, newKey(), 10_000, newKey()).status()).as(role + " creates").isEqualTo(onCreate);
        assertThat(refund(portal, paid, 10_000, newKey()).status()).as(role + " refunds").isEqualTo(onRefund);
        assertThat(call(portal, HttpMethod.GET, keysOf(shop), null).status()).as(role + " sees keys").isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void ownerRemovesAMemberWhoThenLosesTheShop() {
        var shop = shop();
        var member = customerWith(0);
        String members = "/api/v1/merchants/" + shop.id() + "/members";
        post(http(shop.owner()), members, "{\"phone\": \"" + member.phone() + "\", \"role\": \"STAFF\"}");
        assertThat(get(http(member), "/api/v1/merchants").body().path(0).path("role").asString()).isEqualTo("STAFF");
        assertThat(get(http(member), members).status()).isEqualTo(HttpStatus.FORBIDDEN);

        var list = get(http(shop.owner()), members).body();
        assertThat(list.path(1).path("phone").asString()).isEqualTo(member.phone());
        String owner = members + "/" + list.path(0).path("id").asString();
        String staff = members + "/" + list.path(1).path("id").asString();

        assertThat(call(http(shop.owner()), HttpMethod.DELETE, owner, null).text("code")).isEqualTo("role_invalid");
        assertThat(call(http(shop().owner()), HttpMethod.DELETE, staff, null).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(call(http(shop.owner()), HttpMethod.DELETE, staff, null).status()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(get(portal(member, shop), "/api/v1/payment-requests").status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void shopsCannotReachEachOther() {
        var shop = shop();
        var other = shop();
        String paid = paidOrder(shop, 500_000);
        String refund = refund(shop, paid, 10_000).text("id");

        assertThat(payment(other, paid).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(refund(other, paid, 10_000).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(post(http(other), "/api/v1/payment-requests/" + paid + "/expiry", null).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(call(http(other), HttpMethod.GET, "/api/v1/refunds/" + refund, null).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(request(portal(other.owner(), shop), newKey(), 10_000, newKey()).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(call(http(other.owner()), HttpMethod.GET, keysOf(shop), null).status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void apiKeyOnlyOpensTheShopApi() {
        var shop = shop();

        assertThat(call(http(shop), HttpMethod.GET, "/api/v1/accounts/me", null).status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(call(http(shop), HttpMethod.GET, keysOf(shop), null).status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(call(http(), HttpMethod.GET, "/api/v1/payment-requests", null).status()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void revokedExpiredAndForgedKeysAreRefused() {
        var revoked = shop();
        var expired = shop();
        String forged = expired.key().substring(0, expired.key().length() - 5) + "AAAAA";
        String revokedId = call(http(revoked.owner()), HttpMethod.GET, keysOf(revoked), null).body().path(0).path("id").asString();

        call(http(revoked.owner()), HttpMethod.DELETE, keysOf(revoked) + "/" + revokedId, null);
        assertThat(request(revoked, newKey(), 10_000).text("code")).isEqualTo("api_key_revoked");

        assertThat(request(new Shop(expired.id(), expired.owner(), forged), newKey(), 10_000).text("code"))
                .isEqualTo("api_key_invalid");
        jdbc.sql("UPDATE api_keys SET expires_at = now() WHERE merchant_id = :id").param("id", expired.id()).update();
        Answer answer = request(expired, newKey(), 10_000);
        assertThat(answer.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(answer.text("code")).isEqualTo("api_key_expired");
        assertThat(answer.text("correlationId")).isNotEmpty();
    }

    @Test
    void keyIsShownOnceAndNeedsThePin() {
        var shop = shop();

        Answer list = call(http(shop.owner()), HttpMethod.GET, keysOf(shop), null);
        assertThat(list.body().toString()).doesNotContain(shop.key());
        assertThat(call(http(shop.owner()), HttpMethod.POST, keysOf(shop), "{\"pin\": \"000000\"}").status())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void shopMustBeApprovedBeforeItTakesPayments() {
        var owner = customerWith(0);
        var waiting = new Shop(merchants.apply(owner.account().userId(), new Merchants.Application("Shop mới", null, null, null)).id(), owner, null);

        assertThat(request(portal(owner, waiting), newKey(), 10_000, newKey()).text("code")).isEqualTo("merchant_not_active");
    }

    private static String keysOf(Shop shop) {
        return "/api/v1/merchants/" + shop.id() + "/api-keys";
    }
}
