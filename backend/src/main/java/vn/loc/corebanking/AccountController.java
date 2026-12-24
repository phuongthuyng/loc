package vn.loc.corebanking;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.corebanking.BankAccounts.BankAccount;
import vn.loc.ledger.Balance;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.StatementLine;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;

@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {

    record AccountView(String accountNo, String ownerName, Money ledgerBalance, Money reservedBalance, Money availableBalance) {
    }

    record RecipientView(String accountNo, String ownerName) {
    }

    private final BankAccounts accounts;
    private final Ledger ledger;

    AccountController(BankAccounts accounts, Ledger ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
    }

    @GetMapping("/me")
    AccountView mine(@AuthenticationPrincipal Jwt user) {
        BankAccount account = accounts.ofUser(UUID.fromString(user.getSubject()));
        Balance balance = ledger.balance(account.id());
        return new AccountView(account.accountNo(), account.ownerName(),
                balance.ledger(), balance.reserved(), balance.available());
    }

    @GetMapping("/me/statement")
    List<StatementLine> statement(
            @AuthenticationPrincipal Jwt user,
            @RequestParam(defaultValue = "" + Long.MAX_VALUE) long before,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return ledger.statement(accounts.ofUser(UUID.fromString(user.getSubject())).id(), before, limit);
    }

    /** Lets the sender check the name before paying another Lộc customer. */
    @GetMapping("/{accountNo}/owner")
    RecipientView owner(@PathVariable String accountNo) {
        return accounts.byNumber(accountNo)
                .map(account -> new RecipientView(account.accountNo(), account.ownerName()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "account_not_found", "No account has this number"));
    }
}
