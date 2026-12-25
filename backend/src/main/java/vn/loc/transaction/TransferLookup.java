package vn.loc.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.bank.Bank;
import vn.loc.bank.BankOrder;
import vn.loc.bank.BankOrders;
import vn.loc.bank.BankReply;
import vn.loc.ledger.EntryLine;
import vn.loc.ledger.Ledger;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;
import vn.loc.staff.AuditLog;
import vn.loc.staff.Staff;

/** Transfers for employees and for the modules that check them afterwards. */
@Service
public class TransferLookup {

    /** @param internal both accounts are at Lộc */
    public record Summary(UUID id, UUID userId, String reference, TransactionStatus status, boolean internal,
            String toAccountNo, String toName, Money money, Instant createdAt) {
    }

    record Change(TransactionStatus fromStatus, TransactionStatus toStatus, String reason, String source, OffsetDateTime createdAt) {
    }

    /** @param checkCount how often the bank was asked again */
    record Line(UUID id, String reference, Transaction.Type type, TransactionStatus status, UUID userId, String userName,
            String toBank, String toAccountNo, String toName, BigDecimal amount, String currency, int checkCount,
            OffsetDateTime createdAt) {
    }

    record Detail(TransferView transfer, UUID userId, String userName, List<Change> history, List<EntryLine> entries) {
    }

    private final TransactionStore transactions;
    private final Ledger ledger;
    private final BankOrders orders;
    private final Bank bank;
    private final AuditLog audit;
    private final TransactionTemplate transaction;

    TransferLookup(TransactionStore transactions, Ledger ledger, BankOrders orders, Bank bank, AuditLog audit,
            TransactionTemplate transaction) {
        this.transactions = transactions;
        this.ledger = ledger;
        this.orders = orders;
        this.bank = bank;
        this.audit = audit;
        this.transaction = transaction;
    }

    public Optional<Summary> find(UUID id) {
        return transactions.find(id).map(t ->
                new Summary(t.id(), t.userId(), t.reference(), t.status(), t.type() == Transaction.Type.INTERNAL_TRANSFER,
                        t.toAccountNo(), t.toName(), t.money(), t.createdAt()));
    }

    List<Line> latest(List<TransactionStatus> statuses, UUID userId, int limit) {
        return transactions.latest(statuses, userId, limit);
    }

    Detail detail(String reference) {
        Transaction t = transactions.byReference(reference).orElseThrow(TransferLookup::notFound);
        return new Detail(TransferView.of(t), t.userId(), transactions.nameOfSender(t.userId()), transactions.history(t.id()), ledger.entriesOf(TransferService.reference(t)));
    }

    /** Not in one transaction, because the bank may take a while to answer. */
    BankReply.Result askBank(Staff staff, String reference) {
        Transaction t = transactions.byReference(reference).orElseThrow(TransferLookup::notFound);
        if (t.status() != TransactionStatus.UNKNOWN) {
            throw new ApiException(HttpStatus.CONFLICT, "transfer_not_waiting", "The result of this transfer is not in doubt");
        }
        transaction.executeWithoutResult(status ->
                audit.byStaff(staff, "ASKED_BANK", "TRANSACTION", t.id(), null, null, Map.of("reference", reference)));
        return bank.ask(orders.find(BankOrder.Kind.TRANSACTION, t.id()));
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "transfer_not_found", "No transfer has this reference");
    }
}
