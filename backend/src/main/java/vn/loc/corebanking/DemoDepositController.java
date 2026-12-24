package vn.loc.corebanking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.shared.Money;

/** Play money for trying the product. It is still booked on both sides, as money that arrived from a bank. */
@RestController
@ConditionalOnBooleanProperty("loc.demo.enabled")
class DemoDepositController {

    record DepositRequest(@NotNull @Positive @DecimalMax("100000000") BigDecimal amount) {
    }

    private final BankAccounts accounts;
    private final Ledger ledger;

    DemoDepositController(BankAccounts accounts, Ledger ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
    }

    @PostMapping("/api/v1/demo/deposits")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deposit(@AuthenticationPrincipal Jwt user, @Valid @RequestBody DepositRequest request) {
        Money money = Money.vnd(request.amount());
        ledger.post(new Reference(Reference.Type.DEPOSIT, UUID.randomUUID()), "DEMO_DEPOSIT", List.of(
                Posting.debit(ledger.systemAccount(AccountKind.BANK_RECEIVABLE, money.currency()), money),
                Posting.credit(accounts.ofUser(UUID.fromString(user.getSubject())).id(), money)));
    }
}
