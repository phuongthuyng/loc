package vn.loc.transaction;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.bank.BankOrder;
import vn.loc.bank.BankOrderHandler;
import vn.loc.bank.BankReply;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;

/** Decides what an answer from the bank means for a transfer. */
@Service
class TransferResults implements BankOrderHandler {

    private static final Logger log = LoggerFactory.getLogger(TransferResults.class);

    private final TransactionStore transactions;
    private final Ledger ledger;
    private final TransferEvents events;
    private final TransferProperties properties;

    TransferResults(TransactionStore transactions, Ledger ledger, TransferEvents events, TransferProperties properties) {
        this.transactions = transactions;
        this.ledger = ledger;
        this.events = events;
        this.properties = properties;
    }

    @Override
    public BankOrder.Kind kind() {
        return BankOrder.Kind.TRANSACTION;
    }

    @Override
    public String requestedEvent() {
        return TransferEvents.REQUESTED;
    }

    @Override
    public Map<String, Duration> patience() {
        return Map.of(TransactionStatus.PENDING.name(), properties.answerTimeout(),
                TransactionStatus.PROCESSING.name(), properties.dispatchTimeout());
    }

    @Override
    public BankOrder order(UUID id) {
        Transaction t = transactions.find(id).orElseThrow();
        return BankOrder.transfer(t.reference(), t.money(), t.toBank(), t.toAccountNo(), t.toName());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome apply(UUID id, BankReply reply, Source source) {
        Transaction t = transactions.findForUpdate(id).orElseThrow();
        return switch (reply.result()) {
            case SUCCEEDED -> succeed(t, source);
            case REJECTED -> fail(t, reply.failureCode() == null ? "BANK_REJECTED" : reply.failureCode(), source);
            case ACCEPTED -> t.status() == TransactionStatus.PROCESSING
                    ? move(t, TransactionStatus.PENDING, null, source) : Outcome.IGNORED;
            case NO_ANSWER -> t.status() == TransactionStatus.PROCESSING || t.status() == TransactionStatus.PENDING
                    ? move(t, TransactionStatus.UNKNOWN, "NO_ANSWER", source) : Outcome.IGNORED;
            case NOT_FOUND -> Outcome.IGNORED;
        };
    }

    private Outcome succeed(Transaction t, Source source) {
        if (!t.status().isOpen()) {
            return t.status() == TransactionStatus.FAILED ? needsReview(t, "SUCCEEDED") : Outcome.IGNORED;
        }
        ledger.capture(TransferService.reference(t), TransferService.PURPOSE, List.of(
                Posting.debit(t.fromAccountId(), t.money()),
                Posting.credit(ledger.systemAccount(AccountKind.BANK_PAYABLE, t.money().currency()), t.money())));
        move(t, TransactionStatus.SUCCEEDED, null, source);
        events.publish(TransferEvents.SUCCEEDED, t);
        return Outcome.APPLIED;
    }

    private Outcome fail(Transaction t, String failureCode, Source source) {
        if (!t.status().isOpen()) {
            return t.status() == TransactionStatus.SUCCEEDED ? needsReview(t, "REJECTED") : Outcome.IGNORED;
        }
        ledger.release(TransferService.reference(t));
        move(t, TransactionStatus.FAILED, failureCode, source);
        events.publish(TransferEvents.FAILED, t);
        return Outcome.APPLIED;
    }

    private Outcome move(Transaction t, TransactionStatus to, String reason, Source source) {
        transactions.move(t.id(), t.status(), to, reason, source.name());
        return Outcome.APPLIED;
    }

    private Outcome needsReview(Transaction t, String bankSays) {
        log.error("Transfer {} is {} but the bank says {}", t.reference(), t.status(), bankSays);
        return Outcome.NEEDS_REVIEW;
    }
}
