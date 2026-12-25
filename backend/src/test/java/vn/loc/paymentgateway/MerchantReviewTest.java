package vn.loc.paymentgateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import vn.loc.shared.ApiException;

class MerchantReviewTest extends GatewayTest {

    @Autowired
    private MerchantReviews reviews;

    @Test
    void shopIsCorrectedThenApproved() {
        var owner = customerWith(0);
        String id = post(http(owner), "/api/v1/merchants", "{\"name\": \"Shop mới\"}").text("id");
        var reviewer = employee("APPLICATION_REVIEWER");

        assertThat(post(http(reviewer), url(id, "approval"), null).status()).as("tax code is missing").isEqualTo(HttpStatus.CONFLICT);
        assertThat(post(http(reviewer), url(id, "change-request"), "{\"reason\": \"Thiếu mã số thuế\"}").text("status"))
                .isEqualTo("CHANGES_REQUESTED");
        call(http(owner), HttpMethod.PUT, "/api/v1/merchants/" + id + "/application",
                "{\"name\": \"Shop mới\", \"taxCode\": \"0318000215\", \"representative\": \"Nguyễn Minh Anh\"}");
        setPayoutAccount(new Shop(UUID.fromString(id), owner, null), newPhone(), "NGUYEN MINH ANH");

        assertThat(post(http(reviewer), url(id, "approval"), null).text("status")).isEqualTo("ACTIVE");
    }

    @Test
    void demoApprovalStillNeedsACompleteApplication() {
        var owner = customerWith(0);
        UUID id = UUID.fromString(post(http(owner), "/api/v1/merchants",
                "{\"name\": \"Shop mới\", \"taxCode\": \"0318000215\", \"representative\": \"Nguyễn Minh Anh\"}").text("id"));

        assertThatThrownBy(() -> reviews.approveDemo(id)).isInstanceOf(ApiException.class);
        setPayoutAccount(new Shop(id, owner, null), newPhone(), "NGUYEN MINH ANH");
        reviews.approveDemo(id);

        assertThat(get(http(owner), "/api/v1/merchants/" + id).text("status")).isEqualTo("ACTIVE");
    }

    @Test
    void suspensionNeedsTwoPeopleAndStopsPayments() {
        var shop = shop();
        Answer request = post(http(employee("FRAUD_ANALYST")), url(shop.id().toString(), "suspension"), "{\"reason\": \"Nghi lừa đảo\"}");
        assertThat(request(shop, newKey(), 10_000).status()).isEqualTo(HttpStatus.CREATED);

        approve(request);

        assertThat(request(shop, newKey(), 10_000).status().is4xxClientError()).isTrue();
    }

    @Test
    void payoutAccountMustBelongToTheRepresentative() {
        var shop = shop();

        assertThat(setPayoutAccount(shop, newPhone(), "TRAN VAN KHAC").status().is4xxClientError()).isTrue();
        assertThat(setPayoutAccount(shop, newPhone(), "NGUYEN MINH ANH").status()).isEqualTo(HttpStatus.OK);
    }

    private static String url(String id, String action) {
        return "/api/v1/staff/merchants/" + UUID.fromString(id) + "/" + action;
    }
}
