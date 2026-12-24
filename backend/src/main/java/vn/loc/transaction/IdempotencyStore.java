package vn.loc.transaction;

import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.shared.ApiException;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class IdempotencyStore {

    private final JdbcClient jdbc;

    IdempotencyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Claims a key, or returns the response saved under it. A second request with the same key waits on the unique
     * index until the first one commits, then reads its result.
     */
    Optional<String> claim(UUID owner, String endpoint, String key, String requestHash) {
        int inserted = jdbc.sql("""
                INSERT INTO idempotency_keys (id, owner_id, endpoint, key, request_hash)
                VALUES (:id, :owner, :endpoint, :key, :hash) ON CONFLICT (owner_id, endpoint, key) DO NOTHING""")
                .param("id", UUID.randomUUID()).param("owner", owner).param("endpoint", endpoint)
                .param("key", key).param("hash", requestHash).update();
        if (inserted == 1) {
            return Optional.empty();
        }
        Saved saved = jdbc.sql("""
                SELECT request_hash, response::text AS response FROM idempotency_keys
                WHERE owner_id = :owner AND endpoint = :endpoint AND key = :key""")
                .param("owner", owner).param("endpoint", endpoint).param("key", key).query(Saved.class).single();
        if (!saved.requestHash().equals(requestHash)) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                    "This Idempotency-Key was used for a different request");
        }
        return Optional.of(saved.response());
    }

    void save(UUID owner, String endpoint, String key, String response) {
        jdbc.sql("""
                UPDATE idempotency_keys SET response = :response::jsonb
                WHERE owner_id = :owner AND endpoint = :endpoint AND key = :key""")
                .param("response", response).param("owner", owner).param("endpoint", endpoint).param("key", key).update();
    }

    record Saved(String requestHash, String response) {
    }
}
