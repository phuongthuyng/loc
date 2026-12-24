package vn.loc.savings;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.shared.Money;

@Repository
class DepositStore {

    record Rate(int termMonths, BigDecimal rate) {
    }

    private final JdbcClient jdbc;

    DepositStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Rate> ratesOn(LocalDate day) {
        return jdbc.sql("""
                SELECT DISTINCT ON (term_months) term_months, rate FROM savings_rates
                WHERE effective_from <= :day ORDER BY term_months, effective_from DESC""")
                .param("day", day).query(Rate.class).list();
    }

    void insert(Deposit d) {
        jdbc.sql("""
                INSERT INTO savings_deposits (id, user_id, principal, currency, term_months, rate, opened_on, matures_on, renews,
                    status, renewed_from)
                VALUES (:id, :user, :principal, :currency, :term, :rate, :opened, :matures, :renews, 'OPEN', :renewedFrom)""")
                .param("id", d.id()).param("user", d.userId()).param("principal", d.principal()).param("currency", d.currency())
                .param("term", d.termMonths()).param("rate", d.rate()).param("opened", d.openedOn())
                .param("matures", d.maturesOn()).param("renews", d.renews()).param("renewedFrom", d.renewedFrom()).update();
    }

    Optional<Deposit> find(UUID id) {
        return jdbc.sql("SELECT * FROM savings_deposits WHERE id = :id").param("id", id).query(Deposit.class).optional();
    }

    Optional<Deposit> findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM savings_deposits WHERE id = :id FOR UPDATE").param("id", id).query(Deposit.class).optional();
    }

    List<Deposit> ofUser(UUID userId) {
        return jdbc.sql("SELECT * FROM savings_deposits WHERE user_id = :user ORDER BY created_at DESC").param("user", userId)
                .query(Deposit.class).list();
    }

    List<UUID> matured(LocalDate day) {
        return jdbc.sql("SELECT id FROM savings_deposits WHERE status = 'OPEN' AND matures_on <= :day ORDER BY matures_on LIMIT 500")
                .param("day", day).query(UUID.class).list();
    }

    void close(UUID id, Deposit.Status status, Money interest, LocalDate day) {
        int closed = jdbc.sql("""
                UPDATE savings_deposits SET status = :status, interest_paid = :interest, closed_on = :day
                WHERE id = :id AND status = 'OPEN'""")
                .param("status", status.name()).param("interest", interest.amount()).param("day", day).param("id", id).update();
        if (closed != 1) {
            throw new IllegalStateException("deposit " + id + " is already closed");
        }
    }

    void setRenews(UUID id, boolean renews) {
        jdbc.sql("UPDATE savings_deposits SET renews = :renews WHERE id = :id").param("renews", renews).param("id", id).update();
    }
}
