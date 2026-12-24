CREATE TABLE users (
    id          uuid PRIMARY KEY,
    phone       varchar(15)  NOT NULL UNIQUE,
    full_name   varchar(100) NOT NULL,
    kyc_status  varchar(20)  NOT NULL DEFAULT 'NONE',
    status      varchar(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at  timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE user_credentials (
    user_id       uuid PRIMARY KEY REFERENCES users (id),
    pin_hash      varchar(255) NOT NULL,
    failed_count  int          NOT NULL DEFAULT 0,
    locked_until  timestamptz,
    changed_at    timestamptz  NOT NULL DEFAULT now()
);

-- One row per refresh token. Rotating a token revokes its row and adds another with the same family_id.
CREATE TABLE sessions (
    id                  uuid PRIMARY KEY,
    user_id             uuid        NOT NULL REFERENCES users (id),
    family_id           uuid        NOT NULL,
    refresh_token_hash  varchar(64) NOT NULL UNIQUE,
    created_at          timestamptz NOT NULL DEFAULT now(),
    expires_at          timestamptz NOT NULL,
    revoked_at          timestamptz
);
CREATE INDEX sessions_family_idx ON sessions (family_id);
