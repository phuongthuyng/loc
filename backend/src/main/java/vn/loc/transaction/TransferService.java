package vn.loc.transaction;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.corebanking.BankAccounts;
import vn.loc.corebanking.BankAccounts.BankAccount;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;

@Service
class TransferService {

    static final String INSUFFICIENT_FUNDS = "INSUFFICIENT_FUNDS";
    static final String PURPOSE = "TRANSFER";
    private static final String ENDPOINT = "POST /transfers";
    private static final String SOURCE = "CUSTOMER";
    private static final String REFERENCE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    record Command(String toBank, String toAccountNo, String toName, Money money, String note) {
    }

    private final TransactionStore transactions;
    private final IdempotencyStore idempotency;
    private final BankAccounts accounts;
    private final Ledger ledger;
    private final TransferEvents events;
    private final JsonMapper json;
    private final SecureRandom random = new SecureRandom();

    TransferService(TransactionStore transactions, IdempotencyStore idempotency, BankAccounts accounts, Ledger ledger,
            TransferEvents events, JsonMapper json) {
        this.transactions = transactions;
        this.idempotency = idempotency;
        this.accounts = accounts;
        this.ledger = ledger;
        this.events = events;
        this.json = json;
    }

    /** The key, the transaction, the hold and the event are saved together, or none of them is. */
    @Transactional
    public TransferView create(UUID userId, String idempotencyKey, Command command) {
        var saved = idempotency.claim(userId, ENDPOINT, idempotencyKey, hash(command));
        if (saved.isPresent()) {
            return json.readValue(saved.get(), TransferView.class);
        }
        Transaction t = BankAccounts.LOC.equals(command.toBank())
                ? transferInside(userId, command)
                : transferToBank(userId, command);
        TransferView view = TransferView.of(t);
        idempotency.save(userId, ENDPOINT, idempotencyKey, json.writeValueAsString(view));
        return view;
    }

    private Transaction transferInside(UUID userId, Command command) {
        BankAccount from = accounts.ofUser(userId);
        BankAccount to = accounts.byNumber(command.toAccountNo()).orElseThrow(() ->
                new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "RECIPIENT_NOT_FOUND", "No account has this number"));
        if (to.id().equals(from.id())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "SAME_ACCOUNT", "Cannot transfer to the same account");
        }
        Transaction t = insert(from, to.id(), Transaction.Type.INTERNAL_TRANSFER, to.ownerName(), command);
        ledger.lock(List.of(from.id(), to.id()));
        if (hold(t)) {
            ledger.capture(reference(t), PURPOSE, List.of(
                    Posting.debit(from.id(), t.money()), Posting.credit(to.id(), t.money())));
            transactions.move(t.id(), TransactionStatus.PROCESSING, TransactionStatus.SUCCEEDED, null, SOURCE, Duration.ZERO);
            events.publish(TransferEvents.SUCCEEDED, t);
        }
        return transactions.find(t.id()).orElseThrow();
    }

    private Transaction transferToBank(UUID userId, Command command) {
        Transaction t = insert(accounts.ofUser(userId), null, Transaction.Type.BANK_TRANSFER, command.toName(), command);
        if (hold(t)) {
            events.publish(TransferEvents.REQUESTED, t);
        }
        return transactions.find(t.id()).orElseThrow();
    }

    private Transaction insert(BankAccount from, UUID toAccountId, Transaction.Type type, String toName, Command command) {
        var t = new Transaction(UUID.randomUUID(), from.userId(), from.id(), toAccountId, newReference(), type,
                TransactionStatus.CREATED, command.toBank(), command.toAccountNo(), toName, command.note(), command.money(),
                null, Instant.now());
        transactions.insert(t, SOURCE);
        return t;
    }

    private boolean hold(Transaction t) {
        boolean held = ledger.tryHold(reference(t), t.fromAccountId(), t.money());
        transactions.move(t.id(), TransactionStatus.CREATED, held ? TransactionStatus.PROCESSING : TransactionStatus.FAILED,
                held ? null : INSUFFICIENT_FUNDS, SOURCE, Duration.ZERO);
        return held;
    }

    static Reference reference(Transaction t) {
        return new Reference(Reference.Type.TRANSACTION, t.id());
    }

    private String newReference() {
        var reference = new StringBuilder("LOC").append(LocalDate.now(VIETNAM).format(DateTimeFormatter.ofPattern("yyMMdd")));
        for (int i = 0; i < 10; i++) {
            reference.append(REFERENCE_LETTERS.charAt(random.nextInt(REFERENCE_LETTERS.length())));
        }
        return reference.toString();
    }

    private String hash(Command command) {
        try {
            byte[] bytes = json.writeValueAsString(command).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
