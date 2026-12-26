package vn.loc.wallet;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import vn.loc.bank.BankOrderStatus;
import vn.loc.shared.Money;

/** Money that another bank has to move, into the wallet or out of it. */
record WalletOrder(UUID id, UUID userId, UUID linkedBankId, BigDecimal amount, String currency, String reference,
        BankOrderStatus status, String failureCode, OffsetDateTime createdAt) {

    Money money() {
        return new Money(amount, currency);
    }
}
