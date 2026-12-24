package vn.loc.dispute;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class DisputeDeadlines {

    private final DisputeStore store;
    private final Disputes disputes;

    DisputeDeadlines(DisputeStore store, Disputes disputes) {
        this.store = store;
        this.disputes = disputes;
    }

    @Scheduled(fixedDelayString = "${loc.worker.dispute-interval}")
    void run() {
        store.overdue().forEach(disputes::expire);
    }
}
