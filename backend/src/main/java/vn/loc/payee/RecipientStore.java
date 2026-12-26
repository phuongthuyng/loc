package vn.loc.payee;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class RecipientStore {

    enum Action {
        ADDED, CHANGED
    }

    record Change(Action action, String device, OffsetDateTime createdAt) {
    }

    private static final String SELECT = "SELECT id, bank, account_no, name, nickname, favourite, created_at FROM recipients";

    private final JdbcClient jdbc;

    RecipientStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns false when the customer has saved this account before. */
    boolean insert(UUID userId, Recipient r) {
        return jdbc.sql("""
                INSERT INTO recipients (id, user_id, bank, account_no, name, nickname, favourite)
                VALUES (:id, :user, :bank, :no, :name, :nickname, :favourite) ON CONFLICT DO NOTHING""")
                .param("id", r.id()).param("user", userId).param("bank", r.bank()).param("no", r.accountNo())
                .param("name", r.name()).param("nickname", r.nickname()).param("favourite", r.favourite()).update() == 1;
    }

    List<Recipient> ofUser(UUID userId) {
        return jdbc.sql(SELECT + " WHERE user_id = :user ORDER BY favourite DESC, name, id").param("user", userId)
                .query(Recipient.class).list();
    }

    Optional<Recipient> find(UUID userId, UUID id) {
        return jdbc.sql(SELECT + " WHERE user_id = :user AND id = :id").param("user", userId).param("id", id)
                .query(Recipient.class).optional();
    }

    void update(UUID id, String nickname, boolean favourite) {
        jdbc.sql("UPDATE recipients SET nickname = :nickname, favourite = :favourite WHERE id = :id")
                .param("nickname", nickname).param("favourite", favourite).param("id", id).update();
    }

    boolean delete(UUID userId, UUID id) {
        return jdbc.sql("DELETE FROM recipients WHERE user_id = :user AND id = :id").param("user", userId).param("id", id)
                .update() == 1;
    }

    void addChange(UUID id, Action action, String device) {
        jdbc.sql("INSERT INTO recipient_changes (recipient_id, action, device) VALUES (:id, :action, :device)")
                .param("id", id).param("action", action.name()).param("device", device).update();
    }

    List<Change> changes(UUID id) {
        return jdbc.sql("SELECT action, device, created_at FROM recipient_changes WHERE recipient_id = :id ORDER BY id DESC LIMIT 20")
                .param("id", id).query(Change.class).list();
    }
}
