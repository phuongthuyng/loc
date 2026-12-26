package vn.loc.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.identity.PinVerifier;
import vn.loc.offers.Offers;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;
import vn.loc.wallet.PaySource;

@RestController
@RequestMapping("/api/v1")
class BillController {

    private static final List<Integer> CARDS = List.of(20_000, 50_000, 100_000, 200_000, 300_000, 500_000);
    private static final String PIN = "\\d{6}";
    private static final String PHONE = "0\\d{9}";

    record ProviderView(String code, Provider.Category category, String name) {
    }

    record AddRequest(@NotNull Provider provider, @NotNull @Pattern(regexp = "[A-Z0-9]{4,19}") String customerCode) {
    }

    record PayRequest(@NotNull PaySource source, @Pattern(regexp = "[A-Z0-9]{3,20}") String voucher,
            @NotNull @Pattern(regexp = PIN) String pin) {
    }

    record AutopayRequest(@NotNull PaySource source, @NotNull Bill.When when,
            @NotNull @DecimalMin("10000") @DecimalMax("50000000") @Digits(integer = 13, fraction = 0) BigDecimal max,
            @NotNull @Pattern(regexp = PIN) String pin) {
    }

    record RemindRequest(@NotNull Boolean reminds) {
    }

    record TopUpRequest(@NotNull @Pattern(regexp = PHONE) String phone, @NotNull Integer amount, @NotNull PaySource source,
            @NotNull @Pattern(regexp = PIN) String pin) {
    }

    record TopUpPrice(Money money, Money fromAccount, Money fromWallet) {
    }

    record CarrierView(String code, String name, List<TopUpPrice> prices) {
    }

    private final BillService bills;
    private final ServicePayments payments;
    private final Offers offers;
    private final PinVerifier pins;

    BillController(BillService bills, ServicePayments payments, Offers offers, PinVerifier pins) {
        this.bills = bills;
        this.payments = payments;
        this.offers = offers;
        this.pins = pins;
    }

    @GetMapping("/bill-providers")
    List<ProviderView> providers() {
        return Arrays.stream(Provider.values()).filter(p -> p.category != Provider.Category.PREPAID)
                .map(p -> new ProviderView(p.name(), p.category, p.displayName)).toList();
    }

    @GetMapping("/bills")
    BillService.Overview all(@AuthenticationPrincipal Jwt user) {
        return bills.of(id(user));
    }

    @PostMapping("/bills")
    @ResponseStatus(HttpStatus.CREATED)
    BillService.BillView add(@AuthenticationPrincipal Jwt user, @Valid @RequestBody AddRequest request) {
        return bills.add(id(user), request.provider(), request.customerCode());
    }

    @GetMapping("/bills/{id}")
    BillService.BillView get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return bills.get(id(user), id);
    }

    @DeleteMapping("/bills/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        bills.remove(id(user), id);
    }

    @PostMapping("/bills/periods/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    ServicePayments.View pay(@AuthenticationPrincipal Jwt user, @PathVariable UUID id,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody PayRequest request) {
        pins.verify(id(user), request.pin());
        return payments.payBill(id(user), key, id, request.source(), request.voucher());
    }

    @PutMapping("/bills/{id}/autopay")
    BillService.BillView autopay(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody AutopayRequest request) {
        pins.verify(id(user), request.pin());
        return bills.setAutopay(id(user), id, new BillStore.Autopay(request.source(), request.when(), Money.vnd(request.max())));
    }

    @DeleteMapping("/bills/{id}/autopay")
    BillService.BillView stopAutopay(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return bills.setAutopay(id(user), id, null);
    }

    @PutMapping("/bills/{id}/reminder")
    BillService.BillView remind(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody RemindRequest request) {
        return bills.setReminds(id(user), id, request.reminds());
    }

    @GetMapping("/phone-top-ups/offers")
    CarrierView carrier(@RequestParam @Pattern(regexp = PHONE) String phone) {
        Provider carrier = Provider.ofPhone(phone).orElseThrow(() ->
                new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "carrier_unknown", "No carrier uses this number"));
        return new CarrierView(carrier.name(), carrier.displayName, CARDS.stream().map(card -> {
            Money money = Money.vnd(card);
            return new TopUpPrice(money, price(carrier, money, PaySource.ACCOUNT), price(carrier, money, PaySource.WALLET));
        }).toList());
    }

    @PostMapping("/phone-top-ups")
    @ResponseStatus(HttpStatus.CREATED)
    ServicePayments.View topUp(@AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody TopUpRequest request) {
        if (!CARDS.contains(request.amount())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, ApiException.AMOUNT_INVALID, "There is no card for this amount");
        }
        pins.verify(id(user), request.pin());
        return payments.topUpPhone(id(user), key, request.phone(), Money.vnd(request.amount()), request.source());
    }

    @GetMapping("/service-payments/{id}")
    ServicePayments.View payment(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return payments.find(id(user), id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "service_payment_not_found", "No payment has this id"));
    }

    private Money price(Provider carrier, Money money, PaySource source) {
        return money.minus(offers.discount(new Offers.Purchase(Offers.Scope.PHONE_TOP_UP, carrier.displayName, money, source)));
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
