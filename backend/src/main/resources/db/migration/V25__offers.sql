CREATE TABLE vouchers (
    code         varchar(20) PRIMARY KEY,
    scope        varchar(20)    NOT NULL CHECK (scope IN ('BILL', 'PHONE_TOP_UP', 'SHOP')),
    -- OFF lowers the price, CASHBACK is paid into the wallet on the first day of the next month.
    kind         varchar(10)    NOT NULL CHECK (kind IN ('OFF', 'CASHBACK')),
    title        varchar(60)    NOT NULL,
    description  varchar(140)   NOT NULL,
    amount       numeric(19, 4) CHECK (amount > 0),
    percent      numeric(5, 2) CHECK (percent > 0 AND percent <= 100),
    max_amount   numeric(19, 4) CHECK (max_amount > 0),
    min_payment  numeric(19, 4) NOT NULL DEFAULT 0,
    source       varchar(10) CHECK (source IN ('WALLET', 'ACCOUNT')),
    -- A pattern for names without accents, null for every shop.
    shops        varchar(200),
    once_a_month boolean        NOT NULL,
    active       boolean        NOT NULL DEFAULT true,
    CHECK (num_nonnulls(amount, percent) = 1),
    -- A shop always gets the full price from the customer.
    CHECK (scope <> 'SHOP' OR kind = 'CASHBACK')
);
INSERT INTO vouchers (code, scope, kind, title, description, amount, percent, max_amount, min_payment, source, shops, once_a_month) VALUES
    ('BILL10K', 'BILL', 'OFF', 'Giảm 10.000đ', 'Hoá đơn từ 100.000đ', 10000, NULL, NULL, 100000, NULL, NULL, true),
    ('CAFE10', 'SHOP', 'CASHBACK', 'Hoàn 10%', 'Quét QR ở quán cà phê, tối đa 20.000đ', NULL, 10, 20000, 0, NULL,
        '\m(CA PHE|CAFE|COFFEE|TRA SUA|HIGHLANDS|PHUC LONG)\M', true),
    ('PHONE3', 'PHONE_TOP_UP', 'OFF', 'Giảm 3%', 'Nạp điện thoại bằng tài khoản Lộc', NULL, 3, NULL, 0, 'ACCOUNT', NULL, false);

CREATE TABLE voucher_uses (
    payment_id    uuid PRIMARY KEY,
    user_id       uuid        NOT NULL REFERENCES users (id),
    voucher_code  varchar(20) NOT NULL REFERENCES vouchers (code),
    month         date        NOT NULL,
    once          boolean     NOT NULL,
    used_at       timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX voucher_uses_once_idx ON voucher_uses (user_id, voucher_code, month) WHERE once;

CREATE TABLE cashback_payouts (
    id        uuid PRIMARY KEY,
    user_id   uuid           NOT NULL REFERENCES users (id),
    amount    numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency  varchar(3)     NOT NULL,
    paid_at   timestamptz    NOT NULL DEFAULT now()
);

CREATE TABLE cashbacks (
    payment_id  uuid PRIMARY KEY,
    user_id     uuid           NOT NULL REFERENCES users (id),
    amount      numeric(19, 4) NOT NULL CHECK (amount > 0),
    currency    varchar(3)     NOT NULL,
    month       date           NOT NULL,
    payout_id   uuid REFERENCES cashback_payouts (id)
);
CREATE INDEX cashbacks_open_idx ON cashbacks (user_id, month) WHERE payout_id IS NULL;
