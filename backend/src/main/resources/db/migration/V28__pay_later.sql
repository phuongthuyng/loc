-- One row per customer who ever asked for a limit. Its lock guards everything the customer owes.
CREATE TABLE pay_later_accounts (
    user_id          uuid PRIMARY KEY REFERENCES users (id),
    status           varchar(10)    NOT NULL CHECK (status IN ('REFUSED', 'OFFERED', 'ACTIVE', 'CLOSED')),
    job              varchar(60)    NOT NULL,
    income           numeric(19, 4) NOT NULL CHECK (income >= 0),
    other_payments   numeric(19, 4) NOT NULL CHECK (other_payments >= 0),
    -- What the review found, kept because a customer may ask why.
    months_used      int            NOT NULL,
    months_needed    int            NOT NULL,
    income_ok        boolean        NOT NULL,
    record_ok        boolean        NOT NULL,
    granted_limit    numeric(19, 4) NOT NULL CHECK (granted_limit >= 0),
    -- The customer may choose less than was granted.
    credit_limit     numeric(19, 4) NOT NULL CHECK (credit_limit >= 0 AND credit_limit <= granted_limit),
    currency         varchar(3)     NOT NULL,
    billing_day      smallint       NOT NULL CHECK (billing_day BETWEEN 1 AND 28),
    autopay          boolean        NOT NULL DEFAULT false,
    reminds          boolean        NOT NULL DEFAULT true,
    review_again_on  date,
    remind_review    boolean        NOT NULL DEFAULT false,
    reviewed_at      timestamptz    NOT NULL DEFAULT now(),
    activated_at     timestamptz
);

CREATE TABLE pay_later_purchases (
    id          uuid PRIMARY KEY,
    user_id     uuid           NOT NULL REFERENCES pay_later_accounts (user_id),
    payment_id  uuid           NOT NULL UNIQUE REFERENCES payments (id),
    shop_name   varchar(100)   NOT NULL,
    title       varchar(200)   NOT NULL,
    reference   varchar(32)    NOT NULL,
    amount      numeric(19, 4) NOT NULL CHECK (amount > 0),
    refunded    numeric(19, 4) NOT NULL DEFAULT 0 CHECK (refunded >= 0 AND refunded <= amount),
    currency    varchar(3)     NOT NULL,
    created_at  timestamptz    NOT NULL DEFAULT now()
);
CREATE INDEX pay_later_purchases_user_idx ON pay_later_purchases (user_id, created_at DESC);

CREATE TABLE pay_later_payments (
    id          uuid PRIMARY KEY,
    user_id     uuid           NOT NULL REFERENCES pay_later_accounts (user_id),
    amount      numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency    varchar(3)     NOT NULL,
    reference   varchar(32)    NOT NULL UNIQUE,
    automatic   boolean        NOT NULL,
    created_at  timestamptz    NOT NULL DEFAULT now()
);

CREATE TABLE pay_later_installments (
    purchase_id  uuid           NOT NULL REFERENCES pay_later_purchases (id),
    number       smallint       NOT NULL CHECK (number > 0),
    due_on       date           NOT NULL,
    principal    numeric(19, 4) NOT NULL CHECK (principal >= 0),
    fee          numeric(19, 4) NOT NULL CHECK (fee >= 0),
    -- Charged once, and written down when the installment is paid.
    late_fee     numeric(19, 4) NOT NULL DEFAULT 0 CHECK (late_fee >= 0),
    -- CANCELLED when a refund left nothing to pay.
    status       varchar(10)    NOT NULL CHECK (status IN ('DUE', 'PAID', 'CANCELLED')),
    payment_id   uuid REFERENCES pay_later_payments (id),
    PRIMARY KEY (purchase_id, number),
    CHECK ((status = 'PAID') = (payment_id IS NOT NULL))
);
CREATE INDEX pay_later_installments_due_idx ON pay_later_installments (due_on) WHERE status = 'DUE';

-- What the customer has been told, so that each piece of news is sent once.
CREATE TABLE pay_later_notices (
    user_id  uuid        NOT NULL REFERENCES pay_later_accounts (user_id),
    kind     varchar(20) NOT NULL,
    day      date        NOT NULL,
    PRIMARY KEY (user_id, kind, day)
);

ALTER TABLE web_orders ADD COLUMN installments smallint CHECK (installments IN (1, 3, 6));
