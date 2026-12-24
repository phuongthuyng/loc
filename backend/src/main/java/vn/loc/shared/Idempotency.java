package vn.loc.shared;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Runs a request once per key and returns the saved response when the same request comes again. */
@Component
public class Idempotency {

    public static final String HEADER = "Idempotency-Key";
    public static final String KEY_PATTERN = "[A-Za-z0-9_-]{8,64}";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    Idempotency(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** The key is saved in the caller's transaction, so it disappears together with work that failed. */
    @Transactional(propagation = Propagation.MANDATORY)
    public <T> T run(UUID owner, String endpoint, String key, Object request, Class<T> responseType, Supplier<T> work) {
        Optional<String> saved = claim(owner, endpoint, key, Crypto.sha256(json.writeValueAsString(request)));
        if (saved.isPresent()) {
            return json.readValue(saved.get(), responseType);
        }
        T response = work.get();
        jdbc.sql("""
                UPDATE idempotency_keys SET response = :response::jsonb
                WHERE owner_id = :owner AND endpoint = :endpoint AND key = :key""")
                .param("response", json.writeValueAsString(response)).param("owner", owner).param("endpoint", endpoint)
                .param("key", key).update();
        return response;
    }

    /** A second request with the same key waits on the unique index until the first one commits, then reads its result. */
    private Optional<String> claim(UUID owner, String endpoint, String key, String requestHash) {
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
            throw new ApiException(HttpStatus.CONFLICT, "idempotency_conflict",
                    "This Idempotency-Key was used for a different request");
        }
        return Optional.of(saved.response());
    }

    record Saved(String requestHash, String response) {
    }
}
