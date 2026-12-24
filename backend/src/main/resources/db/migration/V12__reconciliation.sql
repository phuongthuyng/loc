INSERT INTO ledger_accounts (id, owner_type, kind, normal_side, currency) VALUES
    ('00000000-0000-0000-0000-000000000005', 'SYSTEM', 'BANK_CASH', 'DEBIT', 'VND'),
    ('00000000-0000-0000-0000-000000000006', 'SYSTEM', 'SUSPENSE', 'DEBIT', 'VND');
INSERT INTO account_balances (account_id, system_account) VALUES
    ('00000000-0000-0000-0000-000000000005', true),
    ('00000000-0000-0000-0000-000000000006', true);

CREATE TABLE reconciliation_runs (
    id              uuid PRIMARY KEY,
    run_date        date        NOT NULL UNIQUE,
    status          varchar(20) NOT NULL CHECK (status IN ('RUNNING', 'COMPLETED', 'FAILED')),
    -- A run before the end of the day covers only a part of it and has to be repeated.
    covers_until    timestamptz NOT NULL,
    matched_count   int         NOT NULL DEFAULT 0,
    mismatch_count  int         NOT NULL DEFAULT 0,
    accounts_off    int         NOT NULL DEFAULT 0,
    started_at      timestamptz NOT NULL DEFAULT now(),
    finished_at     timestamptz
);

CREATE TABLE bank_statement_lines (
    id            uuid PRIMARY KEY,
    run_id        uuid           NOT NULL REFERENCES reconciliation_runs (id),
    provider_ref  varchar(64)    NOT NULL UNIQUE,
    reference     varchar(64)    NOT NULL,
    direction     varchar(3)     NOT NULL CHECK (direction IN ('IN', 'OUT')),
    amount        numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency      varchar(3)     NOT NULL,
    booked_at     timestamptz    NOT NULL
);

CREATE TABLE reconciliation_items (
    id               uuid PRIMARY KEY,
    run_id           uuid        NOT NULL REFERENCES reconciliation_runs (id),
    line_id          uuid UNIQUE REFERENCES bank_statement_lines (id),
    reference_type   varchar(20),
    reference_id     uuid,
    reference        varchar(64) NOT NULL,
    direction        varchar(3)  NOT NULL CHECK (direction IN ('IN', 'OUT')),
    currency         varchar(3)  NOT NULL,
    ledger_amount    numeric(19, 4),
    provider_amount  numeric(19, 4),
    result           varchar(20) NOT NULL
        CHECK (result IN ('MATCHED', 'LEDGER_ONLY', 'BANK_ONLY', 'AMOUNT_DIFFERS', 'NO_ANSWER')),
    resolution       varchar(20),
    note             varchar(500),
    created_at       timestamptz NOT NULL DEFAULT now(),
    resolved_by      uuid REFERENCES staff_users (id),
    resolved_at      timestamptz
);
-- One statement line settles an order. A second one for the same order is a mistake someone has to look at.
CREATE UNIQUE INDEX reconciliation_items_one_match_idx ON reconciliation_items (reference_type, reference_id)
    WHERE result = 'MATCHED';
CREATE INDEX reconciliation_items_reference_idx ON reconciliation_items (reference_type, reference_id);
CREATE INDEX reconciliation_items_open_idx ON reconciliation_items (created_at) WHERE resolved_at IS NULL;
