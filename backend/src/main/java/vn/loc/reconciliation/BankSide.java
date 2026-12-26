package vn.loc.reconciliation;

import java.util.UUID;
import vn.loc.bank.BankOrder;
import vn.loc.bank.StatementLine.Direction;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Reference;

/** Where the ledger books an order of each kind while it waits for the bank statement. */
enum BankSide {
    TRANSACTION(AccountKind.BANK_PAYABLE, Direction.OUT),
    PAYMENT_ATTEMPT(AccountKind.BANK_RECEIVABLE, Direction.IN),
    REFUND(AccountKind.CUSTOMER_PAYABLE, Direction.OUT),
    SETTLEMENT(AccountKind.BANK_PAYABLE, Direction.OUT),
    WALLET_TOP_UP(AccountKind.BANK_RECEIVABLE, Direction.IN),
    WALLET_WITHDRAWAL(AccountKind.BANK_PAYABLE, Direction.OUT),
    SERVICE_PAYMENT(AccountKind.BANK_PAYABLE, Direction.OUT);

    final AccountKind account;
    final Direction direction;

    BankSide(AccountKind account, Direction direction) {
        this.account = account;
        this.direction = direction;
    }

    static BankSide of(BankOrder.Kind kind) {
        return valueOf(kind.name());
    }

    BankOrder.Kind orderKind() {
        return BankOrder.Kind.valueOf(name());
    }

    Reference reference(UUID orderId) {
        return new Reference(Reference.Type.valueOf(name()), orderId);
    }
}
