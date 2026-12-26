package vn.loc.transaction;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.corebanking.BankAccounts;
import vn.loc.corebanking.BankAccounts.BankAccount;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;

@Service
class TransferService {

    static final String INSUFFICIENT_FUNDS = "INSUFFICIENT_FUNDS";
    static final String PURPOSE = "TRANSFER";
    private static final String ENDPOINT = "POST /transfers";
    private static final String SOURCE = "CUSTOMER";

    record Command(String toBank, String toAccountNo, String toName, Money money, String note) {
    }

    private final TransactionStore transactions;
    private final Idempotency idempotency;
    private final BankAccounts accounts;
    private final Ledger ledger;
    private final TransferEvents events;

    TransferService(TransactionStore transactions, Idempotency idempotency, BankAccounts accounts, Ledger ledger,
            TransferEvents events) {
        this.transactions = transactions;
        this.idempotency = idempotency;
        this.accounts = accounts;
        this.ledger = ledger;
        this.events = events;
    }

    /** The key, the transaction, the hold and the event are saved together, or none of them is. */
    @Transactional
    public TransferView create(UUID userId, String idempotencyKey, Command command) {
        return idempotency.run(userId, ENDPOINT, idempotencyKey, command, TransferView.class, () ->
                TransferView.of(BankAccounts.LOC.equals(command.toBank())
                        ? transferInside(userId, command)
                        : transferToBank(userId, command)));
    }

    private Transaction transferInside(UUID userId, Command command) {
        BankAccount from = accounts.ofUser(userId);
        BankAccount to = accounts.byNumber(command.toAccountNo()).orElseThrow(() ->
                new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "recipient_not_found", "No account has this number"));
        if (to.id().equals(from.id())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "same_account", "Cannot transfer to the same account");
        }
        Transaction t = insert(from, to.id(), Transaction.Type.INTERNAL_TRANSFER, to.ownerName(), command);
        ledger.lock(List.of(from.id(), to.id()));
        if (hold(t)) {
            ledger.capture(reference(t), PURPOSE, List.of(
                    Posting.debit(from.id(), t.money()), Posting.credit(to.id(), t.money())));
            transactions.move(t.id(), TransactionStatus.PROCESSING, TransactionStatus.SUCCEEDED, null, SOURCE);
            events.publish(TransferEvents.SUCCEEDED, t);
        }
        return transactions.find(t.id()).orElseThrow();
    }

    private Transaction transferToBank(UUID userId, Command command) {
        BankAccount from = accounts.ofUser(userId);
        ledger.lock(List.of(from.id()));
        if (transactions.hasOpen(from.id(), command.toBank(), command.toAccountNo(), command.money())) {
            throw new ApiException(HttpStatus.CONFLICT, "transfer_in_progress", "The same transfer still waits for its result");
        }
        Transaction t = insert(from, null, Transaction.Type.BANK_TRANSFER, command.toName(), command);
        if (hold(t)) {
            events.publish(TransferEvents.REQUESTED, t);
        }
        return transactions.find(t.id()).orElseThrow();
    }

    private Transaction insert(BankAccount from, UUID toAccountId, Transaction.Type type, String toName, Command command) {
        var t = new Transaction(UUID.randomUUID(), from.userId(), from.id(), toAccountId, Crypto.newReference("LOC"), type,
                TransactionStatus.CREATED, command.toBank(), command.toAccountNo(), toName, command.note(), command.money(),
                null, Instant.now());
        transactions.insert(t, SOURCE);
        return t;
    }

    private boolean hold(Transaction t) {
        boolean held = ledger.tryHold(reference(t), t.fromAccountId(), t.money());
        transactions.move(t.id(), TransactionStatus.CREATED, held ? TransactionStatus.PROCESSING : TransactionStatus.FAILED,
                held ? null : INSUFFICIENT_FUNDS, SOURCE);
        return held;
    }

    static Reference reference(Transaction t) {
        return new Reference(Reference.Type.TRANSACTION, t.id());
    }
}
