package vn.loc.paymentgateway;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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
import vn.loc.shared.ApiException;
import vn.loc.staff.Approval;
import vn.loc.staff.Permission;
import vn.loc.staff.Staff;
import vn.loc.staff.StaffAccess;

@RestController
@RequestMapping("/api/v1/staff")
class StaffSettlementController {

    record Reason(@NotBlank @Size(max = 500) String reason) {
    }

    record Adjustment(@NotNull @Digits(integer = 13, fraction = 0) BigDecimal amount, @NotBlank @Size(max = 500) String reason) {
    }

    record StaffView(String merchantName, @JsonUnwrapped SettlementViews.Summary summary) {
    }

    record StaffDetail(StaffView settlement, List<Settlement.Item> items, List<Settlement.Change> history) {
    }

    private final SettlementStore settlements;
    private final Merchants merchants;
    private final SettlementReviews reviews;
    private final StaffAccess access;

    StaffSettlementController(SettlementStore settlements, Merchants merchants, SettlementReviews reviews, StaffAccess access) {
        this.settlements = settlements;
        this.merchants = merchants;
        this.reviews = reviews;
        this.access = access;
    }

    @GetMapping("/settlements")
    List<StaffView> latest(@AuthenticationPrincipal Staff staff, @RequestParam(required = false) SettlementStatus status,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        access.require(staff, Permission.VIEW_SETTLEMENTS);
        List<Settlement> latest = settlements.latest(status, limit);
        Map<UUID, String> names = merchants.names(latest.stream().map(Settlement::merchantId).distinct().toList());
        return latest.stream().map(s -> new StaffView(names.get(s.merchantId()), SettlementViews.summary(s))).toList();
    }

    @GetMapping("/settlements/{id}")
    StaffDetail get(@AuthenticationPrincipal Staff staff, @PathVariable String id) {
        access.require(staff, Permission.VIEW_SETTLEMENTS);
        Settlement s = settlements.find(PublicId.SETTLEMENT.parse(id)).orElseThrow(PublicId.SETTLEMENT::notFound);
        return new StaffDetail(new StaffView(merchants.get(s.merchantId()).name(), SettlementViews.summary(s)),
                settlements.items(s.id()), settlements.history(s.id()));
    }

    @PostMapping("/settlements/{id}/hold")
    SettlementViews.Summary hold(@AuthenticationPrincipal Staff staff, @PathVariable String id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.HOLD_SETTLEMENTS);
        return SettlementViews.summary(reviews.hold(staff, PublicId.SETTLEMENT.parse(id), reason.reason()));
    }

    @PostMapping("/settlements/{id}/cancellation")
    SettlementViews.Summary cancel(@AuthenticationPrincipal Staff staff, @PathVariable String id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.MANAGE_SETTLEMENTS);
        return SettlementViews.summary(reviews.cancel(staff, PublicId.SETTLEMENT.parse(id), reason.reason()));
    }

    @PostMapping("/settlements/{id}/payout-request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Approval requestPayout(@AuthenticationPrincipal Staff staff, @PathVariable String id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.MANAGE_SETTLEMENTS);
        return reviews.requestPayout(staff, PublicId.SETTLEMENT.parse(id), reason.reason());
    }

    @PostMapping("/merchants/{id}/adjustments")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Approval requestAdjustment(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Adjustment adjustment) {
        access.require(staff, Permission.MANAGE_SETTLEMENTS);
        if (adjustment.amount().signum() == 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, ApiException.AMOUNT_INVALID, "The amount cannot be zero");
        }
        return reviews.requestAdjustment(staff, id, adjustment.amount(), adjustment.reason());
    }
}
