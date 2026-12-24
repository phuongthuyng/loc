package vn.loc.bank;

import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.loc.bank.BankOrderHandler.Source;
import vn.loc.bank.BankReply.Result;

/** Finds orders the bank has not answered and asks again, always with the same reference. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class UnknownResolver {

    private static final Logger log = LoggerFactory.getLogger(UnknownResolver.class);

    private final BankOrders orders;
    private final BankClient bank;

    UnknownResolver(BankOrders orders, BankClient bank) {
        this.orders = orders;
        this.bank = bank;
    }

    @Scheduled(fixedDelayString = "${loc.worker.resolver-interval}")
    void run() {
        for (BankOrderHandler handler : orders.handlers()) {
            handler.patience().forEach((status, age) -> orders.waitingTooLong(handler.kind(), status, age).forEach(safely(
                    id -> orders.apply(handler, id, BankReply.of(Result.NO_ANSWER), Source.TIMEOUT))));
            orders.dueForCheck(handler.kind()).forEach(safely(id -> check(handler, id)));
        }
    }

    private void check(BankOrderHandler handler, UUID id) {
        if (!orders.claimCheck(handler.kind(), id)) {
            return;
        }
        BankOrder order = handler.order(id);
        BankReply reply = bank.query(order);
        orders.apply(handler, id, reply, Source.BANK_CHECK);
        if (reply.result() == Result.NOT_FOUND) {
            orders.apply(handler, id, bank.submit(order), Source.BANK_REPLY);
        }
    }

    /** One bad order must not stop the others. */
    private static Consumer<UUID> safely(Consumer<UUID> work) {
        return id -> {
            try {
                work.accept(id);
            } catch (RuntimeException e) {
                log.error("Could not resolve order {}", id, e);
            }
        };
    }
}
