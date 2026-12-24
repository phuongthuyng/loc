package vn.loc.transaction;

import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;

/**
 * The one place where an answer from the bank changes a transfer, whether it came from the first call, a callback or a
 * later check. The row lock makes these three take turns.
 */
@Service
class BankResults {

    static final String PROVIDER = "BANK_SIMULATOR";
    private static final Logger log = LoggerFactory.getLogger(BankResults.class);

    enum Outcome {
        APPLIED, IGNORED,
        /** The bank contradicts a final result. Nothing changes until people have looked at it. */
        NEEDS_REVIEW
    }

    private final TransactionStore transactions;
    private final Ledger ledger;
    private final TransferEvents events;
    private final TransferProperties properties;
    private final JdbcClient jdbc;

    BankResults(TransactionStore transactions, Ledger ledger, TransferEvents events, TransferProperties properties,
            JdbcClient jdbc) {
        this.transactions = transactions;
        this.ledger = ledger;
        this.events = events;
        this.properties = properties;
        this.jdbc = jdbc;
    }

    @Transactional
    public Outcome apply(UUID transactionId, BankReply reply, String source) {
        Transaction t = transactions.findForUpdate(transactionId).orElseThrow();
        saveProviderRef(t, reply);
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

    private Outcome succeed(Transaction t, String source) {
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

    private Outcome fail(Transaction t, String failureCode, String source) {
        if (!t.status().isOpen()) {
            return t.status() == TransactionStatus.SUCCEEDED ? needsReview(t, "REJECTED") : Outcome.IGNORED;
        }
        ledger.release(TransferService.reference(t));
        move(t, TransactionStatus.FAILED, failureCode, source);
        events.publish(TransferEvents.FAILED, t);
        return Outcome.APPLIED;
    }

    private Outcome move(Transaction t, TransactionStatus to, String reason, String source) {
        transactions.move(t.id(), t.status(), to, reason, source, properties.firstCheckDelay());
        return Outcome.APPLIED;
    }

    private Outcome needsReview(Transaction t, String bankSays) {
        log.error("Transfer {} is {} but the bank says {}", t.reference(), t.status(), bankSays);
        return Outcome.NEEDS_REVIEW;
    }

    private void saveProviderRef(Transaction t, BankReply reply) {
        if (reply.providerRef() == null) {
            return;
        }
        jdbc.sql("""
                INSERT INTO provider_transactions (id, reference_type, reference_id, provider, provider_ref, status)
                VALUES (:id, 'TRANSACTION', :transaction, :provider, :ref, :status)
                ON CONFLICT (provider, provider_ref) DO UPDATE SET status = excluded.status, updated_at = now()""")
                .param("id", UUID.randomUUID()).param("transaction", t.id()).param("provider", PROVIDER)
                .param("ref", reply.providerRef()).param("status", reply.result().name()).update();
    }
}
