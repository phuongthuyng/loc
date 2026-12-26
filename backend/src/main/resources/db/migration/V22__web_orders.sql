-- What a customer prepared on the website. Nothing is held or paid before the PIN was entered in the app.
CREATE TABLE web_orders (
    id             uuid PRIMARY KEY,
    user_id        uuid           NOT NULL REFERENCES users (id),
    kind           varchar(20)    NOT NULL,
    browser        varchar(60),
    to_bank        varchar(10),
    to_account_no  varchar(19),
    to_name        varchar(100)   NOT NULL,
    note           varchar(140),
    order_code     varchar(64),
    payment_id     varchar(40),
    amount         numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency       varchar(3)     NOT NULL,
    status         varchar(20)    NOT NULL,
    transfer_id    uuid REFERENCES transactions (id),
    created_at     timestamptz    NOT NULL DEFAULT now(),
    expires_at     timestamptz    NOT NULL
);
CREATE INDEX web_orders_user_idx ON web_orders (user_id, created_at DESC);
