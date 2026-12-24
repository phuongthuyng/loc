package vn.loc.ledger;

import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Adds the journal and the holds up again and compares them with the stored balances. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
public class LedgerCheck {

    private static final Logger log = LoggerFactory.getLogger(LedgerCheck.class);

    private final JdbcClient jdbc;

    LedgerCheck(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(cron = "0 30 2 * * *", zone = "Asia/Ho_Chi_Minh")
    void daily() {
        List<UUID> wrong = accountsOutOfBalance();
        if (wrong.isEmpty()) {
            log.info("Ledger check passed");
        } else {
            log.error("Ledger check failed for {} accounts: {}", wrong.size(), wrong);
        }
    }

    public List<UUID> accountsOutOfBalance() {
        return jdbc.sql("""
                SELECT a.id FROM ledger_accounts a
                JOIN account_balances b ON b.account_id = a.id
                LEFT JOIN (SELECT l.account_id, sum(CASE WHEN l.side = la.normal_side THEN l.amount ELSE -l.amount END) AS total
                           FROM journal_lines l JOIN ledger_accounts la ON la.id = l.account_id
                           GROUP BY l.account_id) j ON j.account_id = a.id
                LEFT JOIN (SELECT account_id, sum(amount) AS total FROM holds WHERE status = 'ACTIVE'
                           GROUP BY account_id) h ON h.account_id = a.id
                WHERE b.ledger_balance <> coalesce(j.total, 0) OR b.reserved_balance <> coalesce(h.total, 0)""")
                .query(UUID.class).list();
    }
}
