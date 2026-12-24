CREATE TABLE transactions (
    id               uuid PRIMARY KEY,
    user_id          uuid           NOT NULL REFERENCES users (id),
    from_account_id  uuid           NOT NULL REFERENCES ledger_accounts (id),
    to_account_id    uuid REFERENCES ledger_accounts (id),
    reference        varchar(32)    NOT NULL UNIQUE,
    type             varchar(20)    NOT NULL,
    status           varchar(20)    NOT NULL,
    to_bank          varchar(10)    NOT NULL,
    to_account_no    varchar(19)    NOT NULL,
    to_name          varchar(100)   NOT NULL,
    note             varchar(140),
    amount           numeric(19, 4) NOT NULL CHECK (amount > 0),
    fee              numeric(19, 4) NOT NULL DEFAULT 0 CHECK (fee >= 0),
    currency         varchar(3)     NOT NULL,
    failure_code     varchar(50),
    check_count      int            NOT NULL DEFAULT 0,
    next_check_at    timestamptz,
    version          bigint         NOT NULL DEFAULT 0,
    created_at       timestamptz    NOT NULL DEFAULT now(),
    updated_at       timestamptz    NOT NULL DEFAULT now()
);
CREATE INDEX transactions_user_idx ON transactions (user_id, created_at DESC);
CREATE INDEX transactions_open_idx ON transactions (status, updated_at)
    WHERE status IN ('PROCESSING', 'PENDING', 'UNKNOWN');

CREATE TABLE transaction_status_history (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transaction_id  uuid        NOT NULL REFERENCES transactions (id),
    from_status     varchar(20),
    to_status       varchar(20) NOT NULL,
    reason          varchar(100),
    source          varchar(20) NOT NULL,
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX transaction_status_history_idx ON transaction_status_history (transaction_id, id);

CREATE TABLE idempotency_keys (
    id            uuid PRIMARY KEY,
    owner_id      uuid         NOT NULL,
    endpoint      varchar(50)  NOT NULL,
    key           varchar(64)  NOT NULL,
    request_hash  varchar(64)  NOT NULL,
    response      jsonb,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    UNIQUE (owner_id, endpoint, key)
);

CREATE TABLE provider_transactions (
    id              uuid PRIMARY KEY,
    reference_type  varchar(20) NOT NULL,
    reference_id    uuid        NOT NULL,
    provider        varchar(20) NOT NULL,
    provider_ref    varchar(64) NOT NULL,
    status          varchar(20) NOT NULL,
    updated_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (provider, provider_ref)
);

-- Inbox for bank callbacks. The payload is kept word for word for disputes and reconciliation.
CREATE TABLE provider_events (
    id              uuid PRIMARY KEY,
    source          varchar(20) NOT NULL,
    event_id        varchar(64) NOT NULL,
    transaction_id  uuid REFERENCES transactions (id),
    payload         text        NOT NULL,
    outcome         varchar(30),
    received_at     timestamptz NOT NULL DEFAULT now(),
    UNIQUE (source, event_id)
);
