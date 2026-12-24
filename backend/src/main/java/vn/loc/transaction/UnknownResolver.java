package vn.loc.transaction;

import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.loc.transaction.BankReply.Result;

/** Finds transfers the bank has not answered and asks again, always with the same reference. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class UnknownResolver {

    private static final Logger log = LoggerFactory.getLogger(UnknownResolver.class);
    private static final String SOURCE = "BANK_CHECK";

    private final TransactionStore transactions;
    private final BankClient bank;
    private final BankResults results;
    private final TransferProperties properties;

    UnknownResolver(TransactionStore transactions, BankClient bank, BankResults results, TransferProperties properties) {
        this.transactions = transactions;
        this.bank = bank;
        this.results = results;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${loc.worker.resolver-interval}")
    void run() {
        Consumer<UUID> timeOut = id -> results.apply(id, BankReply.of(Result.NO_ANSWER), "TIMEOUT");
        transactions.waitingTooLong(TransactionStatus.PENDING, properties.answerTimeout()).forEach(safely(timeOut));
        transactions.waitingTooLong(TransactionStatus.PROCESSING, properties.dispatchTimeout()).forEach(safely(timeOut));
        transactions.dueForCheck(properties.giveUpAfter()).forEach(safely(this::check));
    }

    private void check(UUID id) {
        if (!transactions.claimCheck(id, properties.firstCheckDelay(), properties.maxCheckDelay())) {
            return;
        }
        Transaction t = transactions.find(id).orElseThrow();
        BankReply reply = bank.query(t.reference());
        if (reply.result() == Result.NOT_FOUND) {
            reply = bank.submit(t);
        }
        results.apply(id, reply, SOURCE);
    }

    /** One bad transfer must not stop the others. */
    private static Consumer<UUID> safely(Consumer<UUID> work) {
        return id -> {
            try {
                work.accept(id);
            } catch (RuntimeException e) {
                log.error("Could not resolve transaction {}", id, e);
            }
        };
    }
}
