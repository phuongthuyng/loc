CREATE TABLE ledger_accounts (
    id           uuid PRIMARY KEY,
    owner_type   varchar(20) NOT NULL,
    owner_id     uuid,
    kind         varchar(30) NOT NULL,
    normal_side  varchar(6)  NOT NULL CHECK (normal_side IN ('DEBIT', 'CREDIT')),
    currency     varchar(3)  NOT NULL,
    status       varchar(20) NOT NULL DEFAULT 'ACTIVE',
    created_at   timestamptz NOT NULL DEFAULT now(),
    UNIQUE NULLS NOT DISTINCT (owner_type, owner_id, kind, currency)
);

-- Read copy of the journal. Only system accounts may go below zero.
CREATE TABLE account_balances (
    account_id        uuid PRIMARY KEY REFERENCES ledger_accounts (id),
    ledger_balance    numeric(19, 4) NOT NULL DEFAULT 0,
    reserved_balance  numeric(19, 4) NOT NULL DEFAULT 0 CHECK (reserved_balance >= 0),
    system_account    boolean        NOT NULL,
    version           bigint         NOT NULL DEFAULT 0,
    updated_at        timestamptz    NOT NULL DEFAULT now(),
    CHECK (system_account OR ledger_balance >= reserved_balance)
);

CREATE TABLE holds (
    id              uuid PRIMARY KEY,
    account_id      uuid           NOT NULL REFERENCES ledger_accounts (id),
    reference_type  varchar(20)    NOT NULL,
    reference_id    uuid           NOT NULL,
    amount          numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency        varchar(3)     NOT NULL,
    status          varchar(10)    NOT NULL CHECK (status IN ('ACTIVE', 'CAPTURED', 'RELEASED')),
    created_at      timestamptz    NOT NULL DEFAULT now(),
    closed_at       timestamptz
);
CREATE UNIQUE INDEX holds_one_active_idx ON holds (reference_type, reference_id) WHERE status = 'ACTIVE';
CREATE INDEX holds_active_account_idx ON holds (account_id) WHERE status = 'ACTIVE';

CREATE TABLE journal_entries (
    id              uuid PRIMARY KEY,
    reference_type  varchar(20) NOT NULL,
    reference_id    uuid        NOT NULL,
    purpose         varchar(30) NOT NULL,
    reversal_of     uuid REFERENCES journal_entries (id),
    created_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (reference_type, reference_id, purpose)
);

CREATE TABLE journal_lines (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    entry_id    uuid           NOT NULL REFERENCES journal_entries (id),
    account_id  uuid           NOT NULL REFERENCES ledger_accounts (id),
    side        varchar(6)     NOT NULL CHECK (side IN ('DEBIT', 'CREDIT')),
    amount      numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency    varchar(3)     NOT NULL
);
CREATE INDEX journal_lines_account_idx ON journal_lines (account_id, id DESC);
CREATE INDEX journal_lines_entry_idx ON journal_lines (entry_id);

CREATE FUNCTION reject_journal_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'the journal is append-only';
END $$;

CREATE TRIGGER journal_entries_append_only BEFORE UPDATE OR DELETE OR TRUNCATE ON journal_entries
    FOR EACH STATEMENT EXECUTE FUNCTION reject_journal_change();
CREATE TRIGGER journal_lines_append_only BEFORE UPDATE OR DELETE OR TRUNCATE ON journal_lines
    FOR EACH STATEMENT EXECUTE FUNCTION reject_journal_change();

-- Checked at commit, once every line of the entry is in place.
CREATE FUNCTION check_entry_balanced() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    checked_entry uuid;
BEGIN
    IF TG_TABLE_NAME = 'journal_entries' THEN
        checked_entry := NEW.id;
    ELSE
        checked_entry := NEW.entry_id;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM journal_lines WHERE entry_id = checked_entry)
        OR EXISTS (SELECT 1 FROM journal_lines WHERE entry_id = checked_entry
                   GROUP BY currency
                   HAVING sum(CASE side WHEN 'DEBIT' THEN amount ELSE -amount END) <> 0) THEN
        RAISE EXCEPTION 'journal entry % is not balanced', checked_entry;
    END IF;
    RETURN NULL;
END $$;

CREATE CONSTRAINT TRIGGER journal_entries_balanced AFTER INSERT ON journal_entries
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_entry_balanced();
CREATE CONSTRAINT TRIGGER journal_lines_balanced AFTER INSERT ON journal_lines
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_entry_balanced();

INSERT INTO ledger_accounts (id, owner_type, kind, normal_side, currency) VALUES
    ('00000000-0000-0000-0000-000000000001', 'SYSTEM', 'BANK_RECEIVABLE', 'DEBIT', 'VND'),
    ('00000000-0000-0000-0000-000000000002', 'SYSTEM', 'BANK_PAYABLE', 'CREDIT', 'VND');
INSERT INTO account_balances (account_id, system_account)
    SELECT id, true FROM ledger_accounts;

CREATE TABLE bank_accounts (
    ledger_account_id  uuid PRIMARY KEY REFERENCES ledger_accounts (id),
    user_id            uuid        NOT NULL REFERENCES users (id),
    account_no         varchar(19) NOT NULL UNIQUE,
    created_at         timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX bank_accounts_user_idx ON bank_accounts (user_id);
