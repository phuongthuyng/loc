package vn.loc.transaction;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.ledger.Ledger;
import vn.loc.shared.ApiException;

/** Gives a finished transfer back with a new, opposite journal entry. The callers make sure that two people agreed. */
@Service
public class TransferReversal {

    private final TransactionStore transactions;
    private final Ledger ledger;
    private final TransferEvents events;

    TransferReversal(TransactionStore transactions, Ledger ledger, TransferEvents events) {
        this.transactions = transactions;
        this.ledger = ledger;
        this.events = events;
    }

    /** @param source what led to it, such as DISPUTE */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reverse(UUID transactionId, String source) {
        Transaction t = transactions.findForUpdate(transactionId).filter(found -> found.status() == TransactionStatus.SUCCEEDED)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "transfer_not_reversible",
                        "Only a finished transfer can be reversed"));
        if (!ledger.tryReverse(TransferService.reference(t), TransferService.PURPOSE)) {
            throw new ApiException(HttpStatus.CONFLICT, "receiver_insufficient",
                    "The receiver no longer has enough money, so nothing was reversed");
        }
        transactions.move(t.id(), TransactionStatus.SUCCEEDED, TransactionStatus.REVERSED, null, source);
        events.publish(TransferEvents.REVERSED, t);
    }
}
