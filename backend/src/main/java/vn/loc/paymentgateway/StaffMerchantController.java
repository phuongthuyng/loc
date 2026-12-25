package vn.loc.paymentgateway;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.paymentgateway.Merchants.Merchant;
import vn.loc.paymentgateway.Merchants.Status;
import vn.loc.staff.Approval;
import vn.loc.staff.Permission;
import vn.loc.staff.Staff;
import vn.loc.staff.StaffAccess;

@RestController
@RequestMapping("/api/v1/staff/merchants")
class StaffMerchantController {

    record Reason(@NotBlank @Size(max = 500) String reason) {
    }

    /** @param missing what has to be corrected before the shop can be approved */
    record MerchantView(UUID id, String name, String website, Status status, String taxCode, String representative,
            Merchants.PayoutAccount payoutAccount, List<String> missing, String reviewNote, BigDecimal feeRate,
            OffsetDateTime createdAt) {

        static MerchantView of(Merchant m) {
            return new MerchantView(m.id(), m.name(), m.website(), m.status(), m.taxCode(), m.representative(),
                    Merchants.payoutAccount(m), MerchantReviews.missing(m), m.reviewNote(), m.feeRate(), m.createdAt());
        }
    }

    private final Merchants merchants;
    private final MerchantReviews reviews;
    private final Webhooks webhooks;
    private final StaffAccess access;

    StaffMerchantController(Merchants merchants, MerchantReviews reviews, Webhooks webhooks, StaffAccess access) {
        this.merchants = merchants;
        this.reviews = reviews;
        this.webhooks = webhooks;
        this.access = access;
    }

    @GetMapping
    List<MerchantView> list(@AuthenticationPrincipal Staff staff, @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        access.require(staff, Permission.VIEW_MERCHANTS);
        return merchants.withStatus(status, limit).stream().map(MerchantView::of).toList();
    }

    /** Messages that did not reach the systems of the shops. */
    @GetMapping("/failed-webhooks")
    List<Webhooks.FailedMessage> failedWebhooks(@AuthenticationPrincipal Staff staff,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        access.require(staff, Permission.VIEW_MERCHANTS);
        return webhooks.failed(limit);
    }

    @PostMapping("/{id}/approval")
    MerchantView approve(@AuthenticationPrincipal Staff staff, @PathVariable UUID id) {
        access.require(staff, Permission.REVIEW_MERCHANTS);
        return MerchantView.of(reviews.approve(staff, id));
    }

    @PostMapping("/{id}/change-request")
    MerchantView requestChanges(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.REVIEW_MERCHANTS);
        return MerchantView.of(reviews.requestChanges(staff, id, reason.reason()));
    }

    @PostMapping("/{id}/rejection")
    MerchantView reject(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.REVIEW_MERCHANTS);
        return MerchantView.of(reviews.reject(staff, id, reason.reason()));
    }

    @PostMapping("/{id}/suspension")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Approval suspend(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.SUSPEND_MERCHANTS);
        return reviews.requestSuspension(staff, id, reason.reason());
    }

    @PostMapping("/{id}/reactivation")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Approval reactivate(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.SUSPEND_MERCHANTS);
        return reviews.requestReactivation(staff, id, reason.reason());
    }
}
