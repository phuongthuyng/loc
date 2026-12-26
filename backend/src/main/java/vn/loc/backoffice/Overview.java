package vn.loc.backoffice;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.loc.shared.Vietnam;
import vn.loc.staff.Permission;
import vn.loc.staff.Staff;

/** The first page of the staff portal: how the day goes, whether the system is healthy and what waits for a person. */
@Service
class Overview {

    /** Work that waits for a person, and the table it waits in. */
    enum Task {
        CUSTOMER_REVIEW(Permission.REVIEW_CUSTOMERS, "identity_checks WHERE status = 'IN_REVIEW'"),
        MERCHANT_REVIEW(Permission.REVIEW_MERCHANTS, "merchants WHERE status = 'PENDING_REVIEW'"),
        DISPUTE(Permission.HANDLE_DISPUTES, "disputes WHERE status IN ('OPEN', 'UNDER_REVIEW')"),
        RECONCILIATION(Permission.VIEW_RECONCILIATION, "reconciliation_items WHERE resolved_at IS NULL"),
        PAYOUT(Permission.VIEW_SETTLEMENTS, "settlements WHERE status IN ('HELD', 'FAILED')"),
        APPROVAL(Permission.APPROVE, "approvals WHERE status = 'PENDING'");

        private final Permission permission;
        private final String source;

        Task(Permission permission, String source) {
            this.permission = permission;
            this.source = source;
        }
    }

    record Waiting(Task task, int count, OffsetDateTime since) {
    }

    /** @param perTwoHours transfers that started in each part of the day */
    record Transfers(int today, int yesterday, int succeeded, int failed, int open, List<Integer> perTwoHours) {
    }

    /**
     * @param accountsOff balances that did not match the journal at the last reconciliation, null before the first one
     * @param unsentEvents events that have waited for Kafka longer than usual
     * @param unanswered transfers without a clear answer from the bank
     */
    record Health(Integer accountsOff, OffsetDateTime ledgerCheckedAt, int unsentEvents, int unanswered, int failingWebhooks) {
    }

    record View(Transfers transfers, Health health, List<Waiting> waiting) {
    }

    private record Count(int count, OffsetDateTime since) {
    }

    private record Counts(int today, int yesterday, int succeeded, int failed, int open) {
    }

    private record Slot(int slot, int count) {
    }

    private static final int SLOTS = 12;

    private final JdbcClient jdbc;

    Overview(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    View of(Staff staff) {
        return new View(transfers(), health(), Arrays.stream(Task.values()).filter(task -> staff.role().may(task.permission))
                .map(this::waiting).filter(Objects::nonNull).toList());
    }

    private Transfers transfers() {
        LocalDate today = Vietnam.today();
        OffsetDateTime start = Vietnam.startOf(today);
        Counts counts = jdbc.sql("""
                SELECT count(*) FILTER (WHERE created_at >= :today) AS today,
                    count(*) FILTER (WHERE created_at < :today) AS yesterday,
                    count(*) FILTER (WHERE created_at >= :today AND status IN ('SUCCEEDED', 'REVERSED')) AS succeeded,
                    count(*) FILTER (WHERE created_at >= :today AND status = 'FAILED') AS failed,
                    count(*) FILTER (WHERE created_at >= :today AND status NOT IN ('SUCCEEDED', 'REVERSED', 'FAILED')) AS open
                FROM transactions WHERE created_at >= :yesterday""")
                .param("today", start).param("yesterday", Vietnam.startOf(today.minusDays(1))).query(Counts.class).single();
        Integer[] slots = new Integer[SLOTS];
        Arrays.fill(slots, 0);
        jdbc.sql("""
                SELECT floor(extract(epoch FROM created_at - :today) / 7200)::int AS slot, count(*) AS count
                FROM transactions WHERE created_at >= :today GROUP BY 1""").param("today", start).query(Slot.class).list()
                .forEach(s -> slots[Math.min(s.slot(), SLOTS - 1)] = s.count());
        return new Transfers(counts.today(), counts.yesterday(), counts.succeeded(), counts.failed(), counts.open(), List.of(slots));
    }

    private Health health() {
        return jdbc.sql("""
                SELECT r.accounts_off, r.finished_at AS ledger_checked_at,
                    (SELECT count(*) FROM outbox_events
                     WHERE published_at IS NULL AND created_at < now() - interval '30 seconds') AS unsent_events,
                    (SELECT count(*) FROM transactions WHERE status = 'UNKNOWN') AS unanswered,
                    (SELECT count(*) FROM webhook_endpoints WHERE failing_since IS NOT NULL) AS failing_webhooks
                FROM (SELECT 1) one LEFT JOIN LATERAL (SELECT accounts_off, finished_at FROM reconciliation_runs
                    WHERE status = 'COMPLETED' ORDER BY finished_at DESC LIMIT 1) r ON true""").query(Health.class).single();
    }

    private Waiting waiting(Task task) {
        Count found = jdbc.sql("SELECT count(*) AS count, min(created_at) AS since FROM " + task.source).query(Count.class).single();
        return found.count() == 0 ? null : new Waiting(task, found.count(), found.since());
    }
}
