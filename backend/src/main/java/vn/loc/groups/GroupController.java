package vn.loc.groups;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.identity.PinVerifier;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;
import vn.loc.wallet.PaySource;

@RestController
@RequestMapping("/api/v1")
class GroupController {

    record PersonRequest(@Pattern(regexp = "0\\d{9}") String phone, @Size(min = 1, max = 60) String name) {

        @AssertTrue(message = "needs a phone number or a name")
        boolean isOneOfBoth() {
            return (phone == null) != (name == null || name.isBlank());
        }

        GroupService.Person person() {
            return new GroupService.Person(phone, name == null ? null : name.strip());
        }
    }

    record CreateRequest(@NotBlank @Size(max = 60) String name, @NotNull @Size(max = GroupService.MOST_MEMBERS - 1) List<@Valid PersonRequest> people) {
    }

    record RenameRequest(@NotBlank @Size(max = 60) String name) {
    }

    record ShareRequest(@NotNull UUID memberId, @NotNull @DecimalMin("1") @Digits(integer = 13, fraction = 0) BigDecimal amount) {
    }

    /** Either {@code among}, to split equally, or {@code shares}. */
    record ExpenseRequest(@NotBlank @Size(max = 100) String title,
            @NotNull @DecimalMin("1000") @DecimalMax("1000000000") @Digits(integer = 13, fraction = 0) BigDecimal amount,
            @NotNull UUID paidBy, @Size(min = 1, max = GroupService.MOST_MEMBERS) List<@NotNull UUID> among,
            @Size(min = 1, max = GroupService.MOST_MEMBERS) List<@Valid ShareRequest> shares) {

        @AssertTrue(message = "needs either people to split between or their shares")
        boolean isOneOfBoth() {
            return (among == null) != (shares == null);
        }
    }

    record PayRequest(@NotNull UUID to, @NotNull @DecimalMin("1") @Digits(integer = 13, fraction = 0) BigDecimal amount,
            @NotNull PaySource source, @NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    record CashRequest(@NotNull UUID to, @NotNull @DecimalMin("1") @Digits(integer = 13, fraction = 0) BigDecimal amount) {
    }

    record AnswerRequest(@NotNull Boolean received) {
    }

    record JoinRequest(UUID memberId) {
    }

    record RemindedView(List<String> names) {
    }

    private final GroupService groups;
    private final PinVerifier pins;

    GroupController(GroupService groups, PinVerifier pins) {
        this.groups = groups;
        this.pins = pins;
    }

    @GetMapping("/groups")
    GroupService.Overview all(@AuthenticationPrincipal Jwt user) {
        return groups.overview(id(user));
    }

    @PostMapping("/groups")
    @ResponseStatus(HttpStatus.CREATED)
    GroupService.View create(@AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key, @Valid @RequestBody CreateRequest request) {
        return groups.create(id(user), key, request.name().strip(), request.people().stream().map(PersonRequest::person).toList());
    }

    @GetMapping("/groups/{id}")
    GroupService.View get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return groups.get(id(user), id);
    }

    @PutMapping("/groups/{id}")
    GroupService.View rename(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody RenameRequest request) {
        return groups.rename(id(user), id, request.name().strip());
    }

    @PostMapping("/groups/{id}/members")
    @ResponseStatus(HttpStatus.CREATED)
    GroupService.View addMember(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody PersonRequest request) {
        return groups.addMember(id(user), id, request.person());
    }

    @DeleteMapping("/groups/{id}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @PathVariable UUID memberId) {
        groups.removeMember(id(user), id, memberId);
    }

    @PostMapping("/groups/{id}/expenses")
    @ResponseStatus(HttpStatus.CREATED)
    GroupService.View addExpense(@AuthenticationPrincipal Jwt user, @PathVariable UUID id,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key, @Valid @RequestBody ExpenseRequest request) {
        Map<UUID, BigDecimal> shares = request.shares() == null ? null : request.shares().stream()
                .collect(Collectors.toMap(ShareRequest::memberId, ShareRequest::amount, BigDecimal::add));
        return groups.addExpense(id(user), key, id, request.title().strip(), Money.vnd(request.amount()), request.paidBy(), request.among(), shares);
    }

    @DeleteMapping("/groups/{id}/expenses/{expenseId}")
    GroupService.View removeExpense(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @PathVariable UUID expenseId) {
        return groups.removeExpense(id(user), id, expenseId);
    }

    @PostMapping("/groups/{id}/reminders")
    RemindedView remind(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return new RemindedView(groups.remind(id(user), id));
    }

    @PostMapping("/groups/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    GroupService.Receipt pay(@AuthenticationPrincipal Jwt user, @PathVariable UUID id,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key, @Valid @RequestBody PayRequest request) {
        pins.verify(id(user), request.pin());
        return groups.pay(id(user), key, id, request.to(), Money.vnd(request.amount()), request.source());
    }

    @GetMapping("/group-payments/{id}")
    GroupService.Receipt payment(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return groups.receipt(id(user), id);
    }

    @PostMapping("/groups/{id}/cash")
    GroupService.View payInCash(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody CashRequest request) {
        return groups.payInCash(id(user), id, request.to(), Money.vnd(request.amount()));
    }

    @PostMapping("/groups/{id}/cash/{paymentId}/answer")
    GroupService.View answerCash(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @PathVariable UUID paymentId,
            @Valid @RequestBody AnswerRequest request) {
        return groups.answerCash(id(user), id, paymentId, request.received());
    }

    @PostMapping("/groups/{id}/received-all")
    GroupService.View receivedAll(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return groups.receivedAll(id(user), id);
    }

    @GetMapping("/group-invites/{code}")
    GroupService.Invite invite(@PathVariable String code) {
        return groups.invite(code);
    }

    @PostMapping("/group-invites/{code}/members")
    GroupService.View join(@AuthenticationPrincipal Jwt user, @PathVariable String code, @RequestBody JoinRequest request) {
        return groups.join(id(user), code, request.memberId());
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
