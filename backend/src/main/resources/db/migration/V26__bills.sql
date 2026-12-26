CREATE TABLE bills (
    id              uuid PRIMARY KEY,
    user_id         uuid         NOT NULL REFERENCES users (id),
    provider        varchar(10)  NOT NULL,
    customer_code   varchar(19)  NOT NULL,
    customer_name   varchar(100) NOT NULL,
    reminds         boolean      NOT NULL DEFAULT true,
    autopay_source  varchar(10) CHECK (autopay_source IN ('WALLET', 'ACCOUNT')),
    autopay_when    varchar(20) CHECK (autopay_when IN ('WHEN_ISSUED', 'BEFORE_DUE')),
    autopay_max     numeric(19, 4) CHECK (autopay_max > 0),
    checked_on      date,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    removed_at      timestamptz,
    CHECK (num_nonnulls(autopay_source, autopay_when, autopay_max) IN (0, 3))
);
CREATE UNIQUE INDEX bills_once_idx ON bills (user_id, provider, customer_code) WHERE removed_at IS NULL;

CREATE TABLE bill_periods (
    id          uuid PRIMARY KEY,
    bill_id     uuid           NOT NULL REFERENCES bills (id),
    month       date           NOT NULL,
    amount      numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency    varchar(3)     NOT NULL,
    used        varchar(40),
    due_on      date           NOT NULL,
    issued_on   date           NOT NULL,
    status      varchar(10)    NOT NULL CHECK (status IN ('DUE', 'PAYING', 'PAID')),
    paid_at     timestamptz,
    UNIQUE (bill_id, month)
);
CREATE INDEX bill_periods_due_idx ON bill_periods (due_on) WHERE status = 'DUE';

-- What the customer was already told about a period.
CREATE TABLE bill_notices (
    period_id  uuid        NOT NULL REFERENCES bill_periods (id),
    kind       varchar(20) NOT NULL,
    told_on    date        NOT NULL,
    PRIMARY KEY (period_id, kind)
);

CREATE TABLE service_payments (
    id                uuid PRIMARY KEY,
    user_id           uuid           NOT NULL REFERENCES users (id),
    period_id         uuid REFERENCES bill_periods (id),
    provider          varchar(10)    NOT NULL,
    customer_code     varchar(19)    NOT NULL,
    customer_name     varchar(100),
    amount            numeric(19, 4) NOT NULL CHECK (amount > 0),
    discount          numeric(19, 4) NOT NULL CHECK (discount >= 0 AND discount < amount),
    currency          varchar(3)     NOT NULL,
    source            varchar(10)    NOT NULL CHECK (source IN ('WALLET', 'ACCOUNT')),
    payer_account_id  uuid           NOT NULL REFERENCES ledger_accounts (id),
    automatic         boolean        NOT NULL,
    reference         varchar(32)    NOT NULL UNIQUE,
    status            varchar(20)    NOT NULL CHECK (status IN ('PROCESSING', 'UNKNOWN', 'SUCCEEDED', 'FAILED')),
    failure_code      varchar(50),
    check_count       int            NOT NULL DEFAULT 0,
    next_check_at     timestamptz,
    created_at        timestamptz    NOT NULL DEFAULT now(),
    updated_at        timestamptz    NOT NULL DEFAULT now()
);
CREATE INDEX service_payments_user_idx ON service_payments (user_id, created_at DESC);
CREATE INDEX service_payments_open_idx ON service_payments (status, updated_at) WHERE status IN ('PROCESSING', 'UNKNOWN');
-- One period cannot be paid twice, not even while the first answer is still missing.
CREATE UNIQUE INDEX service_payments_period_idx ON service_payments (period_id) WHERE status <> 'FAILED';

ALTER TABLE money_entries DROP CONSTRAINT money_entries_source_type_check;
ALTER TABLE money_entries ADD CONSTRAINT money_entries_source_type_check
    CHECK (source_type IN ('TRANSFER', 'SHOP_PAYMENT', 'CARD_PAYMENT', 'WALLET_TRANSFER', 'SERVICE_PAYMENT'));
