package vn.loc.card;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import vn.loc.shared.Idempotency;

@RestController
@RequestMapping("/api/v1/cards")
class CardController {

    private static final String PIN = "\\d{6}";

    record PinRequest(@NotNull @Pattern(regexp = PIN) String pin) {
    }

    record CardPinRequest(@NotNull @Pattern(regexp = PIN) String pin, @NotNull @Pattern(regexp = PIN) String cardPin) {
    }

    record RuleRequest(@NotNull Boolean enabled, @NotNull @PositiveOrZero @DecimalMax("100000000")
            @Digits(integer = 9, fraction = 0) BigDecimal dailyLimit) {
    }

    record RulesRequest(@NotEmpty Map<@NotNull Channel, @NotNull @Valid RuleRequest> rules, @Pattern(regexp = PIN) String pin) {
    }

    private final Cards cards;
    private final CardPaymentStore payments;
    private final PinVerifier pins;

    CardController(Cards cards, CardPaymentStore payments, PinVerifier pins) {
        this.cards = cards;
        this.payments = payments;
        this.pins = pins;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CardView open(@AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody PinRequest request) {
        pins.verify(id(user), request.pin());
        return cards.open(id(user), key);
    }

    @GetMapping
    List<CardView> list(@AuthenticationPrincipal Jwt user) {
        return cards.ofUser(id(user));
    }

    @GetMapping("/{id}")
    CardView get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return CardView.of(cards.get(id(user), id));
    }

    /** POST, so that the PIN is not part of the address and nothing on the way keeps a copy of the answer. */
    @PostMapping("/{id}/secrets")
    ResponseEntity<Cards.Secrets> secrets(@AuthenticationPrincipal Jwt user, @PathVariable UUID id,
            @Valid @RequestBody PinRequest request) {
        pins.verify(id(user), request.pin());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cards.reveal(id(user), id));
    }

    @PutMapping("/{id}/freeze")
    CardView freeze(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return cards.freeze(id(user), id);
    }

    @DeleteMapping("/{id}/freeze")
    CardView unfreeze(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return cards.unfreeze(id(user), id);
    }

    @PostMapping("/{id}/replacement")
    @ResponseStatus(HttpStatus.CREATED)
    CardView replace(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return cards.replace(id(user), id);
    }

    @DeleteMapping("/{id}")
    CardView cancel(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return cards.cancel(id(user), id);
    }

    /** Channels that are not mentioned stay as they are. */
    @PutMapping("/{id}/rules")
    CardView rules(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody RulesRequest request) {
        Map<Channel, Card.Rule> rules = new EnumMap<>(cards.get(id(user), id).rules());
        request.rules().forEach((channel, rule) -> rules.put(channel, new Card.Rule(rule.enabled(), rule.dailyLimit())));
        return cards.changeRules(id(user), id, rules, request.pin());
    }

    @PutMapping("/{id}/pin")
    CardView pin(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody CardPinRequest request) {
        return cards.setPin(id(user), id, request.pin(), request.cardPin());
    }

    @GetMapping("/{id}/changes")
    List<CardStore.Change> changes(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return cards.changes(id(user), id);
    }

    @GetMapping("/{id}/payments")
    List<CardPaymentStore.View> payments(@AuthenticationPrincipal Jwt user, @PathVariable UUID id,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return payments.ofCard(cards.get(id(user), id).id(), limit);
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
