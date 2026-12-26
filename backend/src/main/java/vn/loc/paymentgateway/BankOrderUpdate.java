package vn.loc.paymentgateway;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.loc.bank.BankOrderStatus;

/** The status change shared by the tables {@code payment_attempts} and {@code refunds}. */
final class BankOrderUpdate {

    private BankOrderUpdate() {
    }

    static void move(JdbcClient jdbc, String table, UUID id, BankOrderStatus from, BankOrderStatus to, String failureCode) {
        if (!from.isOpen()) {
            throw new IllegalStateException(table + " " + id + " is already " + from);
        }
        int changed = jdbc.sql("UPDATE " + table + """
                 SET status = :to, failure_code = :failure, updated_at = now(),
                    next_check_at = CASE WHEN :to = 'UNKNOWN' THEN now() END
                WHERE id = :id AND status = :from""")
                .param("to", to.name()).param("failure", failureCode).param("id", id).param("from", from.name()).update();
        if (changed != 1) {
            throw new IllegalStateException(table + " " + id + " is no longer " + from);
        }
    }
}
