-- Set when the bank statement shows the money of this attempt. Only then may it be paid out.
ALTER TABLE payment_attempts ADD COLUMN reconciled_at timestamptz;

CREATE TABLE settlements (
    id             uuid PRIMARY KEY,
    merchant_id    uuid           NOT NULL REFERENCES merchants (id),
    period_date    date           NOT NULL,
    status         varchar(20)    NOT NULL CHECK (status IN
        ('CALCULATED', 'HELD', 'APPROVED', 'PROCESSING', 'UNKNOWN', 'RETRYING', 'PAID', 'FAILED', 'CANCELLED')),
    gross          numeric(19, 4) NOT NULL,
    fee            numeric(19, 4) NOT NULL,
    refund         numeric(19, 4) NOT NULL,
    adjustment     numeric(19, 4) NOT NULL,
    net            numeric(19, 4) NOT NULL CHECK (net > 0),
    currency       varchar(3)     NOT NULL,
    reference      varchar(32)    NOT NULL UNIQUE,
    to_bank        varchar(10),
    to_account_no  varchar(19),
    to_name        varchar(100),
    failure_code   varchar(50),
    retry_count    int            NOT NULL DEFAULT 0,
    check_count    int            NOT NULL DEFAULT 0,
    next_check_at  timestamptz,
    sent_at        timestamptz,
    paid_at        timestamptz,
    created_at     timestamptz    NOT NULL DEFAULT now(),
    updated_at     timestamptz    NOT NULL DEFAULT now(),
    UNIQUE (merchant_id, period_date),
    CHECK (net = gross - fee - refund + adjustment)
);
CREATE INDEX settlements_status_idx ON settlements (status, updated_at);

-- A correction by two people, or the return of a refund that failed after it had been deducted.
CREATE TABLE settlement_adjustments (
    id           uuid PRIMARY KEY,
    merchant_id  uuid           NOT NULL REFERENCES merchants (id),
    amount       numeric(19, 4) NOT NULL CHECK (amount <> 0),
    reason       varchar(500)   NOT NULL,
    approval_id  uuid UNIQUE REFERENCES approvals (id),
    refund_id    uuid UNIQUE REFERENCES refunds (id),
    created_at   timestamptz    NOT NULL DEFAULT now(),
    CHECK (num_nonnulls(approval_id, refund_id) = 1)
);
CREATE INDEX settlement_adjustments_merchant_idx ON settlement_adjustments (merchant_id);

-- Every payment, refund and adjustment is paid out once.
CREATE TABLE settlement_items (
    id             uuid PRIMARY KEY,
    settlement_id  uuid           NOT NULL REFERENCES settlements (id),
    source_type    varchar(20)    NOT NULL CHECK (source_type IN ('PAYMENT', 'REFUND', 'ADJUSTMENT')),
    source_id      uuid           NOT NULL,
    amount         numeric(19, 4) NOT NULL,
    fee            numeric(19, 4) NOT NULL DEFAULT 0,
    UNIQUE (source_type, source_id)
);
CREATE INDEX settlement_items_settlement_idx ON settlement_items (settlement_id);

CREATE TABLE settlement_status_history (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    settlement_id  uuid        NOT NULL REFERENCES settlements (id),
    from_status    varchar(20),
    to_status      varchar(20) NOT NULL,
    reference      varchar(32) NOT NULL,
    reason         varchar(500),
    staff_id       uuid REFERENCES staff_users (id),
    created_at     timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX settlement_status_history_idx ON settlement_status_history (settlement_id, id);
