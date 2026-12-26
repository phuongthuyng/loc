package vn.loc.weborder;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.shared.Money;
import vn.loc.weborder.WebOrder.Kind;
import vn.loc.weborder.WebOrder.Status;

@Repository
class WebOrderStore {

    /** Orders run out by themselves: no job has to mark them. */
    private static final String SELECT = """
            SELECT *, CASE WHEN status = 'WAITING' AND expires_at <= now() THEN 'EXPIRED' ELSE status END AS shown_status
            FROM web_orders""";

    private final JdbcClient jdbc;

    WebOrderStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void insert(WebOrder o, Duration ttl) {
        jdbc.sql("""
                INSERT INTO web_orders (id, user_id, kind, browser, to_bank, to_account_no, to_name, note, order_code, payment_id,
                    installments, amount, currency, status, expires_at)
                VALUES (:id, :user, :kind, :browser, :bank, :no, :name, :note, :order, :payment, :installments, :amount, :currency, 'WAITING',
                    now() + make_interval(secs => :ttl))""")
                .param("id", o.id()).param("user", o.userId()).param("kind", o.kind().name()).param("browser", o.browser())
                .param("bank", o.toBank()).param("no", o.toAccountNo()).param("name", o.toName()).param("note", o.note())
                .param("order", o.orderCode()).param("payment", o.paymentId()).param("installments", o.installments()).param("amount", o.money().amount())
                .param("currency", o.money().currency()).param("ttl", ttl.toSeconds()).update();
    }

    Optional<WebOrder> find(UUID userId, UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id AND user_id = :user").param("id", id).param("user", userId)
                .query(WebOrderStore::map).optional();
    }

    Optional<WebOrder> findForUpdate(UUID userId, UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id AND user_id = :user FOR UPDATE").param("id", id).param("user", userId)
                .query(WebOrderStore::map).optional();
    }

    List<WebOrder> waiting(UUID userId) {
        return jdbc.sql(SELECT + " WHERE user_id = :user AND status = 'WAITING' AND expires_at > now() ORDER BY created_at DESC")
                .param("user", userId).query(WebOrderStore::map).list();
    }

    void cancelWaiting(UUID userId, Kind kind) {
        jdbc.sql("UPDATE web_orders SET status = 'CANCELLED' WHERE user_id = :user AND kind = :kind AND status = 'WAITING'")
                .param("user", userId).param("kind", kind.name()).update();
    }

    void close(UUID id, Status status, UUID transferId) {
        jdbc.sql("UPDATE web_orders SET status = :status, transfer_id = :transfer WHERE id = :id")
                .param("status", status.name()).param("transfer", transferId).param("id", id).update();
    }

    private static WebOrder map(ResultSet rs, int row) throws SQLException {
        return new WebOrder(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), Kind.valueOf(rs.getString("kind")),
                rs.getString("browser"), rs.getString("to_bank"), rs.getString("to_account_no"), rs.getString("to_name"),
                rs.getString("note"), rs.getString("order_code"), rs.getString("payment_id"), rs.getObject("installments", Integer.class),
                new Money(rs.getBigDecimal("amount"), rs.getString("currency")), Status.valueOf(rs.getString("shown_status")),
                rs.getObject("transfer_id", UUID.class), rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("expires_at", OffsetDateTime.class));
    }
}
