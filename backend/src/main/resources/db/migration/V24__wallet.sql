INSERT INTO ledger_accounts (id, owner_type, kind, normal_side, currency) VALUES
    ('00000000-0000-0000-0000-000000000009', 'SYSTEM', 'REWARD_EXPENSE', 'DEBIT', 'VND');
INSERT INTO account_balances (account_id, system_account) VALUES
    ('00000000-0000-0000-0000-000000000009', true);

CREATE TABLE wallet_settings (
    user_id         uuid PRIMARY KEY REFERENCES users (id),
    default_source  varchar(10) NOT NULL CHECK (default_source IN ('WALLET', 'ACCOUNT', 'ASK'))
);

-- Accounts of the customer at other banks. The bank itself confirms who owns them.
CREATE TABLE linked_banks (
    id            uuid PRIMARY KEY,
    user_id       uuid        NOT NULL REFERENCES users (id),
    bank          varchar(10) NOT NULL,
    account_no    varchar(19) NOT NULL,
    status        varchar(10) NOT NULL CHECK (status IN ('PENDING', 'ACTIVE', 'REMOVED')),
    provider_ref  varchar(64) NOT NULL,
    tries         int         NOT NULL DEFAULT 0,
    created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX linked_banks_user_idx ON linked_banks (user_id, created_at);
CREATE UNIQUE INDEX linked_banks_once_idx ON linked_banks (user_id, bank, account_no) WHERE status = 'ACTIVE';

-- Money that stays inside Lộc and moves at once.
CREATE TABLE wallet_moves (
    id            uuid PRIMARY KEY,
    user_id       uuid           NOT NULL REFERENCES users (id),
    kind          varchar(20)    NOT NULL CHECK (kind IN ('FROM_ACCOUNT', 'TO_ACCOUNT', 'TO_WALLET')),
    to_user_id    uuid REFERENCES users (id),
    amount        numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency      varchar(3)     NOT NULL,
    reference     varchar(32)    NOT NULL UNIQUE,
    note          varchar(140),
    created_at    timestamptz    NOT NULL DEFAULT now(),
    CHECK ((kind = 'TO_WALLET') = (to_user_id IS NOT NULL))
);

CREATE TABLE wallet_top_ups (
    id              uuid PRIMARY KEY,
    user_id         uuid           NOT NULL REFERENCES users (id),
    linked_bank_id  uuid           NOT NULL REFERENCES linked_banks (id),
    amount          numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency        varchar(3)     NOT NULL,
    reference       varchar(32)    NOT NULL UNIQUE,
    status          varchar(20)    NOT NULL CHECK (status IN ('PROCESSING', 'UNKNOWN', 'SUCCEEDED', 'FAILED')),
    failure_code    varchar(50),
    check_count     int            NOT NULL DEFAULT 0,
    next_check_at   timestamptz,
    created_at      timestamptz    NOT NULL DEFAULT now(),
    updated_at      timestamptz    NOT NULL DEFAULT now()
);
CREATE INDEX wallet_top_ups_open_idx ON wallet_top_ups (status, updated_at) WHERE status IN ('PROCESSING', 'UNKNOWN');
CREATE INDEX wallet_top_ups_user_idx ON wallet_top_ups (user_id) WHERE status IN ('PROCESSING', 'UNKNOWN');

CREATE TABLE wallet_withdrawals (LIKE wallet_top_ups INCLUDING ALL);
ALTER TABLE wallet_withdrawals ADD FOREIGN KEY (user_id) REFERENCES users (id);
ALTER TABLE wallet_withdrawals ADD FOREIGN KEY (linked_bank_id) REFERENCES linked_banks (id);
