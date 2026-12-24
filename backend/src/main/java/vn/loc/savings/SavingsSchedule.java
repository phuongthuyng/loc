package vn.loc.savings;

import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.loc.shared.Vietnam;

/** Ends terms and makes monthly payments. Each one has its own transaction, so one failure does not stop the others. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class SavingsSchedule {

    private static final Logger log = LoggerFactory.getLogger(SavingsSchedule.class);

    private final DepositStore depositStore;
    private final Deposits deposits;
    private final JarStore jarStore;
    private final Jars jars;

    SavingsSchedule(DepositStore depositStore, Deposits deposits, JarStore jarStore, Jars jars) {
        this.depositStore = depositStore;
        this.deposits = deposits;
        this.jarStore = jarStore;
        this.jars = jars;
    }

    @Scheduled(fixedDelayString = "${loc.worker.savings-interval}")
    void run() {
        LocalDate today = Vietnam.today();
        depositStore.matured(today).forEach(id -> attempt("deposit", id, () -> deposits.mature(id)));
        jarStore.due(today).forEach(id -> attempt("jar", id, () -> jars.payMonthly(id, today)));
    }

    private static void attempt(String what, UUID id, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            log.error("The {} {} could not be processed", what, id, e);
        }
    }
}
