INSERT INTO ledger_accounts (id, owner_type, kind, normal_side, currency) VALUES
    ('00000000-0000-0000-0000-000000000003', 'SYSTEM', 'CUSTOMER_PAYABLE', 'CREDIT', 'VND'),
    ('00000000-0000-0000-0000-000000000004', 'SYSTEM', 'FEE_REVENUE', 'CREDIT', 'VND');
INSERT INTO account_balances (account_id, system_account) VALUES
    ('00000000-0000-0000-0000-000000000003', true),
    ('00000000-0000-0000-0000-000000000004', true);

CREATE TABLE merchants (
    id                 uuid PRIMARY KEY,
    name               varchar(100)  NOT NULL,
    website            varchar(255),
    status             varchar(20)   NOT NULL CHECK (status IN ('PENDING_REVIEW', 'ACTIVE', 'SUSPENDED')),
    fee_rate           numeric(6, 5) NOT NULL CHECK (fee_rate >= 0 AND fee_rate < 1),
    payment_minutes    int           NOT NULL CHECK (payment_minutes BETWEEN 5 AND 1440),
    wallet_account_id  uuid          NOT NULL UNIQUE REFERENCES ledger_accounts (id),
    created_at         timestamptz   NOT NULL DEFAULT now()
);

CREATE TABLE merchant_members (
    id           uuid PRIMARY KEY,
    merchant_id  uuid        NOT NULL REFERENCES merchants (id),
    user_id      uuid        NOT NULL REFERENCES users (id),
    role         varchar(20) NOT NULL CHECK (role IN ('OWNER', 'MANAGER', 'ACCOUNTANT', 'STAFF')),
    created_at   timestamptz NOT NULL DEFAULT now(),
    UNIQUE (merchant_id, user_id)
);
CREATE INDEX merchant_members_user_idx ON merchant_members (user_id);

-- Only a hash is kept. The full key is shown once, when it is created.
CREATE TABLE api_keys (
    id            uuid PRIMARY KEY,
    merchant_id   uuid        NOT NULL REFERENCES merchants (id),
    created_by    uuid        NOT NULL REFERENCES users (id),
    prefix        varchar(20) NOT NULL UNIQUE,
    secret_hash   varchar(64) NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now(),
    expires_at    timestamptz NOT NULL,
    last_used_at  timestamptz,
    revoked_at    timestamptz
);
CREATE INDEX api_keys_merchant_idx ON api_keys (merchant_id);
