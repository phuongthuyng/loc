package vn.loc.wallet;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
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
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.corebanking.BankAccounts;
import vn.loc.identity.PinVerifier;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.StatementLine;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;

@RestController
@RequestMapping("/api/v1/wallet")
class WalletController {

    private static final String LOWEST = "10000";

    record WalletView(Money balance, Money ledgerBalance, Money limit, DefaultSource defaultSource, List<BankView> banks) {
    }

    record BankView(UUID id, String bank, String accountNo) {

        static BankView of(LinkedBank bank) {
            return new BankView(bank.id(), bank.bank(), bank.accountNo());
        }
    }

    record MoveRequest(UUID bankId, @NotNull @DecimalMin(LOWEST) @Digits(integer = 13, fraction = 0) BigDecimal amount,
            @NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    record SendRequest(@NotNull @Pattern(regexp = "0\\d{9}") String phone,
            @NotNull @DecimalMin("1000") @Digits(integer = 13, fraction = 0) BigDecimal amount, @Size(max = 140) String note,
            @NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    record SettingsRequest(@NotNull DefaultSource defaultSource) {
    }

    record LinkRequest(@NotNull @Pattern(regexp = "[A-Z]{2,10}") String bank, @NotNull @Pattern(regexp = "\\d{6,19}") String accountNo) {
    }

    record CodeRequest(@NotNull @Pattern(regexp = "\\d{6}") String code) {
    }

    record Receiver(String phone, String name) {
    }

    private final Wallets wallets;
    private final WalletMoves moves;
    private final LinkedBanks banks;
    private final Ledger ledger;
    private final PinVerifier pins;
    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;

    WalletController(Wallets wallets, WalletMoves moves, LinkedBanks banks, Ledger ledger, PinVerifier pins, JdbcClient jdbc,
            TransactionTemplate transaction) {
        this.wallets = wallets;
        this.moves = moves;
        this.banks = banks;
        this.ledger = ledger;
        this.pins = pins;
        this.jdbc = jdbc;
        this.transaction = transaction;
    }

    @GetMapping
    WalletView get(@AuthenticationPrincipal Jwt user) {
        var balance = wallets.balance(id(user));
        DefaultSource source = jdbc.sql("SELECT default_source FROM wallet_settings WHERE user_id = :user").param("user", id(user))
                .query(DefaultSource.class).optional().orElse(DefaultSource.WALLET);
        return new WalletView(balance.available(), balance.ledger(), Wallets.LIMIT, source,
                banks.active(id(user)).stream().map(BankView::of).toList());
    }

    @GetMapping("/statement")
    List<StatementLine> statement(@AuthenticationPrincipal Jwt user, @RequestParam(defaultValue = "" + Long.MAX_VALUE) long before,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return ledger.statement(transaction.execute(status -> wallets.accountId(id(user), PaySource.WALLET)), before, limit);
    }

    @PutMapping("/settings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void change(@AuthenticationPrincipal Jwt user, @Valid @RequestBody SettingsRequest request) {
        jdbc.sql("""
                INSERT INTO wallet_settings (user_id, default_source) VALUES (:user, :source)
                ON CONFLICT (user_id) DO UPDATE SET default_source = excluded.default_source""")
                .param("user", id(user)).param("source", request.defaultSource().name()).update();
    }

    @PostMapping("/top-ups")
    @ResponseStatus(HttpStatus.CREATED)
    WalletMoves.View topUp(@AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody MoveRequest request) {
        pins.verify(id(user), request.pin());
        return moves.topUp(id(user), key, request.bankId(), Money.vnd(request.amount()));
    }

    @PostMapping("/withdrawals")
    @ResponseStatus(HttpStatus.CREATED)
    WalletMoves.View withdraw(@AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody MoveRequest request) {
        pins.verify(id(user), request.pin());
        return moves.withdraw(id(user), key, request.bankId(), Money.vnd(request.amount()));
    }

    @GetMapping("/receivers/{phone}")
    Receiver receiver(@AuthenticationPrincipal Jwt user, @PathVariable @Pattern(regexp = "0\\d{9}") String phone) {
        BankAccounts.BankAccount receiver = moves.receiver(id(user), phone);
        return new Receiver(receiver.accountNo(), receiver.ownerName());
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    WalletMoves.View send(@AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody SendRequest request) {
        pins.verify(id(user), request.pin());
        return moves.send(id(user), key, request.phone(), Money.vnd(request.amount()), request.note());
    }

    @GetMapping("/moves/{id}")
    WalletMoves.View move(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return moves.find(id(user), id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "wallet_move_not_found", "Nothing has this id"));
    }

    @PostMapping("/banks")
    @ResponseStatus(HttpStatus.CREATED)
    BankView link(@AuthenticationPrincipal Jwt user, @Valid @RequestBody LinkRequest request) {
        return BankView.of(banks.start(id(user), request.bank(), request.accountNo()));
    }

    @PostMapping("/banks/{id}/confirmation")
    BankView confirm(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody CodeRequest request) {
        return BankView.of(banks.confirm(id(user), id, request.code()));
    }

    @DeleteMapping("/banks/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unlink(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        banks.remove(id(user), id);
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
