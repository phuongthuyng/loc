CREATE TABLE payments (
    id            uuid PRIMARY KEY,
    merchant_id   uuid           NOT NULL REFERENCES merchants (id),
    order_code    varchar(64)    NOT NULL,
    description   varchar(140),
    amount        numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency      varchar(3)     NOT NULL,
    return_url    varchar(500),
    status        varchar(20)    NOT NULL CHECK (status IN ('PENDING', 'SUCCEEDED', 'EXPIRED')),
    fee_rate      numeric(6, 5),
    fee_amount    numeric(19, 4),
    expires_at    timestamptz    NOT NULL,
    paid_at       timestamptz,
    created_at    timestamptz    NOT NULL DEFAULT now(),
    UNIQUE (merchant_id, order_code)
);
CREATE INDEX payments_merchant_idx ON payments (merchant_id, created_at DESC);
CREATE INDEX payments_expiry_idx ON payments (expires_at) WHERE status = 'PENDING';

CREATE TABLE payment_attempts (
    id                uuid PRIMARY KEY,
    payment_id        uuid        NOT NULL REFERENCES payments (id),
    attempt_no        int         NOT NULL,
    method            varchar(20) NOT NULL CHECK (method IN ('VIETQR', 'LOC')),
    status            varchar(20) NOT NULL CHECK (status IN ('PROCESSING', 'UNKNOWN', 'SUCCEEDED', 'FAILED')),
    reference         varchar(32) NOT NULL UNIQUE,
    payer_account_id  uuid REFERENCES ledger_accounts (id),
    failure_code      varchar(50),
    check_count       int         NOT NULL DEFAULT 0,
    next_check_at     timestamptz,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    UNIQUE (payment_id, attempt_no)
);
-- An order is paid at most once, and a new try has to wait until the previous one is known to have failed.
CREATE UNIQUE INDEX payment_attempts_one_success_idx ON payment_attempts (payment_id) WHERE status = 'SUCCEEDED';
CREATE UNIQUE INDEX payment_attempts_one_open_idx ON payment_attempts (payment_id) WHERE status IN ('PROCESSING', 'UNKNOWN');
CREATE INDEX payment_attempts_open_idx ON payment_attempts (status, updated_at) WHERE status IN ('PROCESSING', 'UNKNOWN');

CREATE TABLE refunds (
    id             uuid PRIMARY KEY,
    payment_id     uuid           NOT NULL REFERENCES payments (id),
    reference      varchar(32)    NOT NULL UNIQUE,
    amount         numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency       varchar(3)     NOT NULL,
    reason         varchar(140),
    status         varchar(20)    NOT NULL CHECK (status IN ('PROCESSING', 'UNKNOWN', 'SUCCEEDED', 'FAILED')),
    failure_code   varchar(50),
    created_by     uuid REFERENCES users (id),
    api_key_id     uuid REFERENCES api_keys (id),
    check_count    int            NOT NULL DEFAULT 0,
    next_check_at  timestamptz,
    created_at     timestamptz    NOT NULL DEFAULT now(),
    updated_at     timestamptz    NOT NULL DEFAULT now(),
    CHECK (num_nonnulls(created_by, api_key_id) = 1)
);
CREATE INDEX refunds_payment_idx ON refunds (payment_id);
CREATE INDEX refunds_open_idx ON refunds (status, updated_at) WHERE status IN ('PROCESSING', 'UNKNOWN');

-- Each time the bank was told or asked about a refund, and what it said.
CREATE TABLE refund_attempts (
    id          uuid PRIMARY KEY,
    refund_id   uuid        NOT NULL REFERENCES refunds (id),
    attempt_no  int         NOT NULL,
    action      varchar(10) NOT NULL CHECK (action IN ('SEND', 'QUERY')),
    result      varchar(20) NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    UNIQUE (refund_id, attempt_no)
);
