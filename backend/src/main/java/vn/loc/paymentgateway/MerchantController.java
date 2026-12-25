package vn.loc.paymentgateway;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.identity.PinVerifier;
import vn.loc.ledger.Balance;
import vn.loc.ledger.Ledger;
import vn.loc.paymentgateway.MerchantRole.Permission;
import vn.loc.paymentgateway.Merchants.Merchant;
import vn.loc.shared.Money;

@RestController
@RequestMapping("/api/v1/merchants")
class MerchantController {

    record Application(@NotBlank @Size(max = 100) String name, @Size(max = 255) String website,
            @Pattern(regexp = "\\d{10}(-?\\d{3})?") String taxCode, @Size(max = 100) String representative) {

        Merchants.Application stripped() {
            return new Merchants.Application(name.strip(), website, taxCode, representative == null ? null : representative.strip());
        }
    }

    record PayoutAccountRequest(
            @NotNull @Pattern(regexp = "[A-Z]{2,10}") String bank, @NotNull @Pattern(regexp = "\\d{6,19}") String accountNo,
            @NotBlank @Size(max = 100) String name, @NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    record Invitation(@NotNull @Pattern(regexp = "0\\d{9}") String phone, @NotNull MerchantRole role) {
    }

    record PinRequest(@NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    /** @param role what the person asking may do in this shop */
    record MerchantView(UUID id, String name, String website, String taxCode, String representative, MerchantRole role,
            Merchants.Status status, String reviewNote, BigDecimal feeRate, Merchants.PayoutAccount payoutAccount, Money walletBalance, Money availableBalance) {
    }

    private final Merchants merchants;
    private final MerchantAccess access;
    private final ApiKeys keys;
    private final PinVerifier pins;
    private final Ledger ledger;

    MerchantController(Merchants merchants, MerchantAccess access, ApiKeys keys, PinVerifier pins, Ledger ledger) {
        this.merchants = merchants;
        this.access = access;
        this.keys = keys;
        this.pins = pins;
        this.ledger = ledger;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MerchantView apply(Authentication user, @Valid @RequestBody Application application) {
        UUID ownerId = UUID.fromString(user.getName());
        return view(merchants.apply(ownerId, application.stripped()), ownerId);
    }

    @GetMapping
    List<MerchantView> mine(Authentication user) {
        UUID userId = UUID.fromString(user.getName());
        return merchants.ofUser(userId).stream().map(merchant -> view(merchant, userId)).toList();
    }

    @GetMapping("/{merchantId}")
    MerchantView get(Authentication user, @PathVariable UUID merchantId) {
        Caller member = access.require(user, merchantId, Permission.VIEW);
        return view(merchants.get(merchantId), member.userId());
    }

    @PutMapping("/{merchantId}/application")
    MerchantView correct(Authentication user, @PathVariable UUID merchantId, @Valid @RequestBody Application application) {
        Caller owner = access.require(user, merchantId, Permission.MANAGE);
        return view(merchants.correct(merchantId, application.stripped()), owner.userId());
    }

    @PutMapping("/{merchantId}/payout-account")
    MerchantView changePayoutAccount(Authentication user, @PathVariable UUID merchantId,
            @Valid @RequestBody PayoutAccountRequest request) {
        Caller owner = access.require(user, merchantId, Permission.MANAGE);
        pins.verify(owner.userId(), request.pin());
        return view(merchants.changePayoutAccount(merchantId, owner.userId(),
                new Merchants.PayoutAccount(request.bank(), request.accountNo(), request.name().strip())), owner.userId());
    }

    @PostMapping("/{merchantId}/members")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void invite(Authentication user, @PathVariable UUID merchantId, @Valid @RequestBody Invitation invitation) {
        Caller owner = access.require(user, merchantId, Permission.MANAGE);
        merchants.invite(merchantId, owner.userId(), invitation.phone(), invitation.role());
    }

    @GetMapping("/{merchantId}/members")
    List<Merchants.Member> members(Authentication user, @PathVariable UUID merchantId) {
        access.require(user, merchantId, Permission.MANAGE);
        return merchants.members(merchantId);
    }

    @DeleteMapping("/{merchantId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(Authentication user, @PathVariable UUID merchantId, @PathVariable UUID memberId) {
        Caller owner = access.require(user, merchantId, Permission.MANAGE);
        merchants.removeMember(merchantId, owner.userId(), memberId);
    }

    /** Asks for the PIN again, because a key can give money back without a person. */
    @PostMapping("/{merchantId}/api-keys")
    @ResponseStatus(HttpStatus.CREATED)
    ApiKeys.NewKey createKey(Authentication user, @PathVariable UUID merchantId, @Valid @RequestBody PinRequest request) {
        Caller owner = access.require(user, merchantId, Permission.MANAGE);
        pins.verify(owner.userId(), request.pin());
        return keys.create(owner);
    }

    @GetMapping("/{merchantId}/api-keys")
    List<ApiKeys.KeyView> keys(Authentication user, @PathVariable UUID merchantId) {
        access.require(user, merchantId, Permission.MANAGE);
        return keys.ofMerchant(merchantId);
    }

    @DeleteMapping("/{merchantId}/api-keys/{keyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revokeKey(Authentication user, @PathVariable UUID merchantId, @PathVariable UUID keyId) {
        access.require(user, merchantId, Permission.MANAGE);
        keys.revoke(merchantId, keyId);
    }

    private MerchantView view(Merchant merchant, UUID userId) {
        Balance balance = ledger.balance(merchant.walletAccountId());
        return new MerchantView(merchant.id(), merchant.name(), merchant.website(), merchant.taxCode(),
                merchant.representative(), merchants.roleOf(merchant.id(), userId).orElseThrow(), merchant.status(), merchant.reviewNote(),
                merchant.feeRate(), Merchants.payoutAccount(merchant), balance.ledger(), balance.available());
    }
}
