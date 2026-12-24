package vn.loc.paymentgateway;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.paymentgateway.MerchantRole.Permission;

/** Payouts as the shop sees them. */
@RestController
@RequestMapping("/api/v1/settlements")
class SettlementController {

    private final SettlementStore settlements;
    private final MerchantAccess access;

    SettlementController(SettlementStore settlements, MerchantAccess access) {
        this.settlements = settlements;
        this.access = access;
    }

    @GetMapping
    List<SettlementViews.Summary> latest(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int limit) {
        Caller caller = access.require(user, merchantId, Permission.VIEW_SETTLEMENTS);
        return settlements.ofMerchant(caller.merchantId(), limit).stream().map(SettlementViews::summary).toList();
    }

    /** What the next payout would be if the day ended now. */
    @GetMapping("/upcoming")
    @Transactional
    SettlementViews.Upcoming upcoming(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId) {
        Caller caller = access.require(user, merchantId, Permission.VIEW_SETTLEMENTS);
        var total = SettlementService.total(caller.merchantId(), null, settlements.collect(caller.merchantId(), OffsetDateTime.now()));
        return SettlementViews.upcoming(total, settlements.waitingForStatement(caller.merchantId()));
    }

    @GetMapping("/{id}")
    SettlementViews.Detail get(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId, @PathVariable String id) {
        Caller caller = access.require(user, merchantId, Permission.VIEW_SETTLEMENTS);
        Settlement settlement = settlements.find(PublicId.SETTLEMENT.parse(id))
                .filter(s -> s.merchantId().equals(caller.merchantId())).orElseThrow(PublicId.SETTLEMENT::notFound);
        // The history names employees and their reasons, which are not for shops.
        return new SettlementViews.Detail(SettlementViews.summary(settlement), settlements.items(settlement.id()), null);
    }
}
