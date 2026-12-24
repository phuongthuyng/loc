INSERT INTO ledger_accounts (id, owner_type, kind, normal_side, currency) VALUES
    ('00000000-0000-0000-0000-000000000007', 'SYSTEM', 'CARD_PAYABLE', 'CREDIT', 'VND');
INSERT INTO account_balances (account_id, system_account) VALUES
    ('00000000-0000-0000-0000-000000000007', true);

CREATE TABLE cards (
    id                uuid PRIMARY KEY,
    user_id           uuid           NOT NULL REFERENCES users (id),
    account_id        uuid           NOT NULL REFERENCES ledger_accounts (id),
    number_encrypted  varchar(200)   NOT NULL,
    -- Finds a card by its number without decrypting the others.
    number_hash       varchar(64)    NOT NULL UNIQUE,
    last4             varchar(4)     NOT NULL,
    holder_name       varchar(100)   NOT NULL,
    expires_on        date           NOT NULL,
    status            varchar(20)    NOT NULL CHECK (status IN ('ACTIVE', 'FROZEN', 'CANCELLED')),
    online_enabled    boolean        NOT NULL,
    online_limit      numeric(19, 4) NOT NULL CHECK (online_limit >= 0),
    store_enabled     boolean        NOT NULL,
    store_limit       numeric(19, 4) NOT NULL CHECK (store_limit >= 0),
    atm_enabled       boolean        NOT NULL,
    atm_limit         numeric(19, 4) NOT NULL CHECK (atm_limit >= 0),
    pin_hash          varchar(200),
    wrong_tries       int            NOT NULL DEFAULT 0,
    created_at        timestamptz    NOT NULL DEFAULT now()
);
CREATE INDEX cards_user_idx ON cards (user_id, created_at DESC);

CREATE TABLE card_changes (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    card_id     uuid        NOT NULL REFERENCES cards (id),
    action      varchar(30) NOT NULL,
    detail      varchar(200),
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX card_changes_idx ON card_changes (card_id, id DESC);

CREATE TABLE card_payments (
    id               uuid PRIMARY KEY,
    card_id          uuid           NOT NULL REFERENCES cards (id),
    network_ref      varchar(64)    NOT NULL UNIQUE,
    channel          varchar(10)    NOT NULL CHECK (channel IN ('ONLINE', 'STORE', 'ATM')),
    merchant_name    varchar(100)   NOT NULL,
    category_code    varchar(4)     NOT NULL,
    amount           numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency         varchar(3)     NOT NULL,
    status           varchar(20)    NOT NULL CHECK (status IN ('AUTHORIZED', 'CAPTURED', 'RELEASED', 'DECLINED')),
    decline_reason   varchar(30),
    captured_amount  numeric(19, 4),
    refunded_amount  numeric(19, 4) NOT NULL DEFAULT 0,
    created_at       timestamptz    NOT NULL DEFAULT now(),
    updated_at       timestamptz    NOT NULL DEFAULT now(),
    CHECK ((status = 'DECLINED') = (decline_reason IS NOT NULL)),
    CHECK ((status = 'CAPTURED') = (captured_amount IS NOT NULL)),
    CHECK (captured_amount > 0 AND captured_amount <= amount),
    CHECK (refunded_amount >= 0 AND refunded_amount <= coalesce(captured_amount, 0))
);
CREATE INDEX card_payments_card_idx ON card_payments (card_id, created_at DESC);
CREATE INDEX card_payments_held_idx ON card_payments (created_at) WHERE status = 'AUTHORIZED';

CREATE TABLE card_refunds (
    id           uuid PRIMARY KEY,
    payment_id   uuid           NOT NULL REFERENCES card_payments (id),
    network_ref  varchar(64)    NOT NULL UNIQUE,
    amount       numeric(19, 4) NOT NULL CHECK (amount > 0),
    created_at   timestamptz    NOT NULL DEFAULT now()
);
