-- One row for each side a customer sees. Built from events, so it can lag a little behind the ledger.
CREATE TABLE money_entries (
    id            uuid PRIMARY KEY,
    user_id       uuid           NOT NULL REFERENCES users (id),
    source_type   varchar(20)    NOT NULL CHECK (source_type IN ('TRANSFER', 'SHOP_PAYMENT', 'CARD_PAYMENT')),
    source_id     uuid           NOT NULL,
    direction     varchar(3)     NOT NULL CHECK (direction IN ('IN', 'OUT')),
    counterparty  varchar(100)   NOT NULL,
    amount        numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency      varchar(3)     NOT NULL,
    category      varchar(20),
    happened_at   timestamptz    NOT NULL,
    UNIQUE (source_type, source_id, user_id),
    CHECK ((direction = 'OUT') = (category IS NOT NULL))
);
CREATE INDEX money_entries_user_idx ON money_entries (user_id, happened_at DESC);

-- What a customer chose for a shop or a person, used for the next payments to them.
CREATE TABLE category_rules (
    user_id       uuid         NOT NULL REFERENCES users (id),
    counterparty  varchar(100) NOT NULL,
    category      varchar(20)  NOT NULL,
    PRIMARY KEY (user_id, counterparty)
);

-- A plan counts from its month on, until a later one replaces it. Past months keep the plan they had.
CREATE TABLE budget_plans (
    id        uuid PRIMARY KEY,
    user_id   uuid NOT NULL REFERENCES users (id),
    month     date NOT NULL CHECK (extract(day FROM month) = 1),
    UNIQUE (user_id, month)
);

CREATE TABLE budget_lines (
    plan_id   uuid           NOT NULL REFERENCES budget_plans (id) ON DELETE CASCADE,
    category  varchar(20)    NOT NULL,
    amount    numeric(19, 4) NOT NULL CHECK (amount > 0),
    PRIMARY KEY (plan_id, category)
);
