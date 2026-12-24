CREATE TABLE staff_users (
    id                     uuid PRIMARY KEY,
    email                  varchar(255) NOT NULL UNIQUE CHECK (email = lower(email)),
    full_name              varchar(100) NOT NULL,
    role                   varchar(30)  NOT NULL
        CHECK (role IN ('SUPPORT', 'OPERATIONS', 'APPLICATION_REVIEWER', 'FRAUD_ANALYST', 'ACCOUNTANT', 'ADMIN')),
    status                 varchar(20)  NOT NULL CHECK (status IN ('INVITED', 'ACTIVE', 'LOCKED')),
    password_hash          varchar(255),
    totp_secret_encrypted  varchar(255),
    -- The time step of the last accepted code, so a code that was seen on a screen cannot be used again.
    totp_last_step         bigint       NOT NULL DEFAULT 0,
    failed_count           int          NOT NULL DEFAULT 0,
    locked_until           timestamptz,
    setup_code_hash        varchar(64),
    setup_expires_at       timestamptz,
    last_sign_in_at        timestamptz,
    created_at             timestamptz  NOT NULL DEFAULT now(),
    CHECK (status <> 'ACTIVE' OR password_hash IS NOT NULL AND totp_secret_encrypted IS NOT NULL)
);

CREATE TABLE staff_sessions (
    id             uuid PRIMARY KEY,
    staff_user_id  uuid        NOT NULL REFERENCES staff_users (id),
    token_hash     varchar(64) NOT NULL UNIQUE,
    ip             varchar(45),
    verified_at    timestamptz NOT NULL DEFAULT now(),
    last_seen_at   timestamptz NOT NULL DEFAULT now(),
    expires_at     timestamptz NOT NULL,
    revoked_at     timestamptz
);
CREATE INDEX staff_sessions_user_idx ON staff_sessions (staff_user_id) WHERE revoked_at IS NULL;

CREATE TABLE audit_logs (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_type      varchar(10) NOT NULL CHECK (actor_type IN ('STAFF', 'CUSTOMER', 'SYSTEM')),
    actor_id        uuid,
    role            varchar(30),
    action          varchar(50) NOT NULL,
    target_type     varchar(30) NOT NULL,
    target_id       varchar(64),
    reason          varchar(500),
    before          jsonb,
    after           jsonb,
    ip              varchar(45),
    correlation_id  varchar(64),
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX audit_logs_target_idx ON audit_logs (target_type, target_id, id DESC);
CREATE INDEX audit_logs_actor_idx ON audit_logs (actor_id, id DESC);

CREATE FUNCTION reject_audit_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'the audit log is append-only';
END $$;

CREATE TRIGGER audit_logs_append_only BEFORE UPDATE OR DELETE OR TRUNCATE ON audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION reject_audit_change();
