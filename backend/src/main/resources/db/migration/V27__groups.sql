CREATE TABLE split_groups (
    id           uuid PRIMARY KEY,
    name         varchar(60) NOT NULL,
    -- Whoever has the code may read the group, and join it with a Lộc account.
    invite_code  varchar(40) NOT NULL UNIQUE,
    created_at   timestamptz NOT NULL DEFAULT now(),
    settled_at   timestamptz
);

CREATE TABLE split_members (
    id         uuid PRIMARY KEY,
    group_id   uuid         NOT NULL REFERENCES split_groups (id),
    -- Null for a person who does not use Lộc.
    user_id    uuid REFERENCES users (id),
    name       varchar(100) NOT NULL,
    -- Several people join in one transaction and keep the order in which they were named.
    joined_at  timestamptz  NOT NULL DEFAULT clock_timestamp(),
    left_at    timestamptz
);
CREATE UNIQUE INDEX split_members_user_idx ON split_members (user_id, group_id) WHERE left_at IS NULL;
CREATE INDEX split_members_group_idx ON split_members (group_id);

CREATE TABLE split_expenses (
    id          uuid PRIMARY KEY,
    group_id    uuid           NOT NULL REFERENCES split_groups (id),
    title       varchar(100)   NOT NULL,
    amount      numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency    varchar(3)     NOT NULL,
    paid_by     uuid           NOT NULL REFERENCES split_members (id),
    created_by  uuid           NOT NULL REFERENCES split_members (id),
    created_at  timestamptz    NOT NULL DEFAULT now(),
    removed_at  timestamptz
);
CREATE INDEX split_expenses_group_idx ON split_expenses (group_id, created_at DESC);

CREATE TABLE split_shares (
    expense_id  uuid           NOT NULL REFERENCES split_expenses (id),
    member_id   uuid           NOT NULL REFERENCES split_members (id),
    amount      numeric(19, 4) NOT NULL CHECK (amount > 0),
    PRIMARY KEY (expense_id, member_id)
);

CREATE TABLE split_payments (
    id           uuid PRIMARY KEY,
    group_id     uuid           NOT NULL REFERENCES split_groups (id),
    from_member  uuid           NOT NULL REFERENCES split_members (id),
    to_member    uuid           NOT NULL REFERENCES split_members (id),
    amount       numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency     varchar(3)     NOT NULL,
    method       varchar(10)    NOT NULL CHECK (method IN ('LOC', 'CASH')),
    source       varchar(10) CHECK (source IN ('WALLET', 'ACCOUNT')),
    -- Cash counts only after the person who should have it says so.
    status       varchar(10)    NOT NULL CHECK (status IN ('WAITING', 'DONE', 'REFUSED')),
    reference    varchar(32)    NOT NULL UNIQUE,
    created_at   timestamptz    NOT NULL DEFAULT now(),
    CHECK (from_member <> to_member),
    CHECK ((method = 'LOC') = (source IS NOT NULL))
);
CREATE INDEX split_payments_group_idx ON split_payments (group_id, created_at);
CREATE UNIQUE INDEX split_payments_waiting_idx ON split_payments (group_id, from_member, to_member) WHERE status = 'WAITING';

CREATE TABLE split_reminders (
    group_id     uuid        NOT NULL REFERENCES split_groups (id),
    from_member  uuid        NOT NULL REFERENCES split_members (id),
    to_member    uuid        NOT NULL REFERENCES split_members (id),
    reminded_at  timestamptz NOT NULL,
    PRIMARY KEY (group_id, from_member, to_member)
);

ALTER TABLE money_entries DROP CONSTRAINT money_entries_source_type_check;
ALTER TABLE money_entries ADD CONSTRAINT money_entries_source_type_check
    CHECK (source_type IN ('TRANSFER', 'SHOP_PAYMENT', 'CARD_PAYMENT', 'WALLET_TRANSFER', 'SERVICE_PAYMENT', 'GROUP_PAYMENT'));
