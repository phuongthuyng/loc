package vn.loc.card;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.card.Card.Rule;

@Repository
class CardStore {

    record Change(String action, String detail, OffsetDateTime createdAt) {
    }

    private final JdbcClient jdbc;

    CardStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void insert(Card card, String numberHash) {
        jdbc.sql("""
                INSERT INTO cards (id, user_id, account_id, number_encrypted, number_hash, last4, holder_name, expires_on, status,
                    online_enabled, online_limit, store_enabled, store_limit, atm_enabled, atm_limit)
                VALUES (:id, :user, :account, :number, :hash, :last4, :holder, :expires, :status,
                    :onlineEnabled, :onlineLimit, :storeEnabled, :storeLimit, :atmEnabled, :atmLimit)""")
                .param("id", card.id()).param("user", card.userId()).param("account", card.accountId())
                .param("number", card.numberEncrypted()).param("hash", numberHash).param("last4", card.last4())
                .param("holder", card.holderName()).param("expires", card.expiresOn()).param("status", card.status().name())
                .params(ruleParams(card.rules())).update();
    }

    List<Card> ofUser(UUID userId) {
        return jdbc.sql("SELECT * FROM cards WHERE user_id = :user ORDER BY created_at DESC").param("user", userId)
                .query(CardStore::map).list();
    }

    Optional<Card> find(UUID id) {
        return jdbc.sql("SELECT * FROM cards WHERE id = :id").param("id", id).query(CardStore::map).optional();
    }

    Optional<Card> findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM cards WHERE id = :id FOR UPDATE").param("id", id).query(CardStore::map).optional();
    }

    Optional<Card> byNumberForUpdate(String numberHash) {
        return jdbc.sql("SELECT * FROM cards WHERE number_hash = :hash FOR UPDATE").param("hash", numberHash)
                .query(CardStore::map).optional();
    }

    /** Opening a card locks the customer, so two requests at once cannot both take the last free place. */
    int countOpenLocked(UUID userId) {
        jdbc.sql("SELECT id FROM users WHERE id = :user FOR NO KEY UPDATE").param("user", userId).query(UUID.class).single();
        return jdbc.sql("SELECT count(*) FROM cards WHERE user_id = :user AND status <> 'CANCELLED'").param("user", userId)
                .query(Integer.class).single();
    }

    void setStatus(UUID id, Card.Status status) {
        jdbc.sql("UPDATE cards SET status = :status, wrong_tries = 0 WHERE id = :id")
                .param("status", status.name()).param("id", id).update();
    }

    void setRules(UUID id, Map<Channel, Rule> rules) {
        jdbc.sql("""
                UPDATE cards SET online_enabled = :onlineEnabled, online_limit = :onlineLimit, store_enabled = :storeEnabled,
                    store_limit = :storeLimit, atm_enabled = :atmEnabled, atm_limit = :atmLimit WHERE id = :id""")
                .params(ruleParams(rules)).param("id", id).update();
    }

    void setPin(UUID id, String pinHash) {
        jdbc.sql("UPDATE cards SET pin_hash = :hash, wrong_tries = 0 WHERE id = :id").param("hash", pinHash).param("id", id).update();
    }

    void setWrongTries(UUID id, int tries) {
        jdbc.sql("UPDATE cards SET wrong_tries = :tries WHERE id = :id").param("tries", tries).param("id", id).update();
    }

    void addChange(UUID cardId, String action, String detail) {
        jdbc.sql("INSERT INTO card_changes (card_id, action, detail) VALUES (:card, :action, :detail)")
                .param("card", cardId).param("action", action).param("detail", detail).update();
    }

    List<Change> changes(UUID cardId) {
        return jdbc.sql("SELECT action, detail, created_at FROM card_changes WHERE card_id = :card ORDER BY id DESC")
                .param("card", cardId).query(Change.class).list();
    }

    private static Map<String, Object> ruleParams(Map<Channel, Rule> rules) {
        Map<String, Object> params = new HashMap<>();
        rules.forEach((channel, rule) -> {
            params.put(channel.name().toLowerCase() + "Enabled", rule.enabled());
            params.put(channel.name().toLowerCase() + "Limit", rule.dailyLimit());
        });
        return params;
    }

    private static Card map(ResultSet rs, int row) throws SQLException {
        Map<Channel, Rule> rules = new EnumMap<>(Channel.class);
        for (Channel channel : Channel.values()) {
            String column = channel.name().toLowerCase();
            rules.put(channel, new Rule(rs.getBoolean(column + "_enabled"), rs.getBigDecimal(column + "_limit")));
        }
        return new Card(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getObject("account_id", UUID.class),
                rs.getString("number_encrypted"), rs.getString("last4"), rs.getString("holder_name"),
                rs.getObject("expires_on", LocalDate.class), Card.Status.valueOf(rs.getString("status")), rules,
                rs.getString("pin_hash"), rs.getInt("wrong_tries"), rs.getObject("created_at", OffsetDateTime.class));
    }
}
