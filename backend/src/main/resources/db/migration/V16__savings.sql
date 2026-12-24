INSERT INTO ledger_accounts (id, owner_type, kind, normal_side, currency) VALUES
    ('00000000-0000-0000-0000-000000000008', 'SYSTEM', 'INTEREST_EXPENSE', 'DEBIT', 'VND');
INSERT INTO account_balances (account_id, system_account) VALUES
    ('00000000-0000-0000-0000-000000000008', true);

-- A new rate is a new row, so a deposit that renews on a past day still gets the rate of that day.
CREATE TABLE savings_rates (
    term_months     int           NOT NULL CHECK (term_months > 0),
    effective_from  date          NOT NULL,
    rate            numeric(6, 5) NOT NULL CHECK (rate > 0 AND rate < 1),
    PRIMARY KEY (term_months, effective_from)
);
INSERT INTO savings_rates (term_months, effective_from, rate) VALUES
    (1, '2026-01-01', 0.032),
    (3, '2026-01-01', 0.038),
    (6, '2026-01-01', 0.052),
    (12, '2026-01-01', 0.056);

CREATE TABLE savings_deposits (
    id             uuid PRIMARY KEY,
    user_id        uuid           NOT NULL REFERENCES users (id),
    principal      numeric(19, 4) NOT NULL CHECK (principal > 0),
    currency       varchar(3)     NOT NULL,
    term_months    int            NOT NULL,
    rate           numeric(6, 5)  NOT NULL,
    opened_on      date           NOT NULL,
    matures_on     date           NOT NULL CHECK (matures_on > opened_on),
    renews         boolean        NOT NULL,
    status         varchar(20)    NOT NULL CHECK (status IN ('OPEN', 'PAID_OUT', 'RENEWED', 'CLOSED_EARLY')),
    interest_paid  numeric(19, 4),
    closed_on      date,
    -- One period can be renewed once.
    renewed_from   uuid UNIQUE REFERENCES savings_deposits (id),
    created_at     timestamptz    NOT NULL DEFAULT now(),
    CHECK ((status = 'OPEN') = (closed_on IS NULL)),
    CHECK ((status = 'OPEN') = (interest_paid IS NULL))
);
CREATE INDEX savings_deposits_user_idx ON savings_deposits (user_id, created_at DESC);
CREATE INDEX savings_deposits_due_idx ON savings_deposits (matures_on) WHERE status = 'OPEN';

CREATE TABLE jars (
    id               uuid PRIMARY KEY,
    user_id          uuid           NOT NULL REFERENCES users (id),
    name             varchar(50)    NOT NULL,
    target           numeric(19, 4) NOT NULL CHECK (target > 0),
    target_date      date,
    balance          numeric(19, 4) NOT NULL DEFAULT 0 CHECK (balance >= 0),
    currency         varchar(3)     NOT NULL,
    monthly_amount   numeric(19, 4) CHECK (monthly_amount > 0),
    monthly_day      int CHECK (monthly_day BETWEEN 1 AND 31),
    next_deposit_on  date,
    missed_tries     int            NOT NULL DEFAULT 0,
    round_up         boolean        NOT NULL,
    status           varchar(10)    NOT NULL CHECK (status IN ('OPEN', 'CLOSED')),
    created_at       timestamptz    NOT NULL DEFAULT now(),
    CHECK (num_nonnulls(monthly_amount, monthly_day) IN (0, 2)),
    CHECK (status = 'OPEN' OR balance = 0)
);
CREATE INDEX jars_user_idx ON jars (user_id, created_at);
CREATE INDEX jars_due_idx ON jars (next_deposit_on) WHERE status = 'OPEN';
CREATE UNIQUE INDEX jars_one_round_up_idx ON jars (user_id) WHERE round_up AND status = 'OPEN';

CREATE TABLE jar_moves (
    id          uuid PRIMARY KEY,
    jar_id      uuid           NOT NULL REFERENCES jars (id),
    kind        varchar(20)    NOT NULL CHECK (kind IN ('DEPOSIT', 'MONTHLY', 'ROUND_UP', 'WITHDRAWAL')),
    amount      numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency    varchar(3)     NOT NULL,
    created_at  timestamptz    NOT NULL DEFAULT now()
);
CREATE INDEX jar_moves_jar_idx ON jar_moves (jar_id, created_at DESC);
