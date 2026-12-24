package vn.loc.paymentgateway;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;

/** Keys look like {@code loc_live_<prefix>_<secret>}. The prefix finds the row, the secret proves the key. */
@Service
class ApiKeys {

    static final String START = "loc_live_";
    private static final Pattern FORMAT = Pattern.compile(START + "([0-9a-f]{12})_([A-Za-z0-9_-]{43})");

    enum Status {
        ACTIVE, EXPIRED, REVOKED
    }

    record NewKey(UUID id, String key, OffsetDateTime expiresAt) {
    }

    record KeyView(UUID id, String hint, Status status, OffsetDateTime createdAt, OffsetDateTime lastUsedAt,
            OffsetDateTime expiresAt) {
    }

    private record Row(UUID id, UUID merchantId, String prefix, String secretHash, OffsetDateTime createdAt,
            OffsetDateTime expiresAt, OffsetDateTime lastUsedAt, OffsetDateTime revokedAt) {

        Status status() {
            if (revokedAt != null) {
                return Status.REVOKED;
            }
            return expiresAt.isBefore(OffsetDateTime.now()) ? Status.EXPIRED : Status.ACTIVE;
        }
    }

    private final JdbcClient jdbc;
    private final GatewayProperties properties;

    ApiKeys(JdbcClient jdbc, GatewayProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    NewKey create(Caller owner) {
        UUID id = UUID.randomUUID();
        String prefix = Crypto.sha256(Crypto.randomToken()).substring(0, 12);
        String secret = Crypto.randomToken();
        OffsetDateTime expiresAt = OffsetDateTime.now().plus(properties.apiKeyTtl());
        // A plain hash is enough: the secret is 256 random bits, so it cannot be guessed from the hash.
        jdbc.sql("""
                INSERT INTO api_keys (id, merchant_id, created_by, prefix, secret_hash, expires_at)
                VALUES (:id, :merchant, :user, :prefix, :hash, :expires)""")
                .param("id", id).param("merchant", owner.merchantId()).param("user", owner.userId())
                .param("prefix", prefix).param("hash", Crypto.sha256(secret)).param("expires", expiresAt).update();
        return new NewKey(id, START + prefix + "_" + secret, expiresAt);
    }

    List<KeyView> ofMerchant(UUID merchantId) {
        return jdbc.sql("SELECT * FROM api_keys WHERE merchant_id = :merchant ORDER BY created_at DESC")
                .param("merchant", merchantId).query(Row.class).list().stream()
                .map(k -> new KeyView(k.id(), START + k.prefix(), k.status(), k.createdAt(), k.lastUsedAt(), k.expiresAt()))
                .toList();
    }

    void revoke(UUID merchantId, UUID keyId) {
        int found = jdbc.sql("""
                UPDATE api_keys SET revoked_at = coalesce(revoked_at, now()) WHERE id = :id AND merchant_id = :merchant""")
                .param("id", keyId).param("merchant", merchantId).update();
        if (found == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "api_key_not_found", "This shop has no such key");
        }
    }

    ApiKeyAuthentication authenticate(String key) {
        Matcher parts = FORMAT.matcher(key);
        if (!parts.matches()) {
            throw invalid();
        }
        Row row = jdbc.sql("SELECT * FROM api_keys WHERE prefix = :prefix").param("prefix", parts.group(1))
                .query(Row.class).optional().orElseThrow(ApiKeys::invalid);
        if (!Crypto.sameText(row.secretHash(), Crypto.sha256(parts.group(2)))) {
            throw invalid();
        }
        switch (row.status()) {
            case REVOKED -> throw new ApiException(HttpStatus.UNAUTHORIZED, "api_key_revoked", "This key was revoked");
            case EXPIRED -> throw new ApiException(HttpStatus.UNAUTHORIZED, "api_key_expired", "This key has expired");
            case ACTIVE -> markUsed(row.id());
        }
        return new ApiKeyAuthentication(row.merchantId(), row.id());
    }

    /** At most one write a minute, so a busy shop does not turn every request into an update of the same row. */
    private void markUsed(UUID keyId) {
        jdbc.sql("""
                UPDATE api_keys SET last_used_at = now()
                WHERE id = :id AND (last_used_at IS NULL OR last_used_at < now() - interval '1 minute')""")
                .param("id", keyId).update();
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "api_key_invalid", "This key is not valid");
    }
}
