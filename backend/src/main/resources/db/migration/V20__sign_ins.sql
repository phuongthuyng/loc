-- Every try to sign in with a known phone number, so that a customer can spot one that was not theirs.
CREATE TABLE sign_ins (
    id           uuid PRIMARY KEY,
    user_id      uuid        NOT NULL REFERENCES users (id),
    session_id   uuid,
    device_name  varchar(60),
    device_id    uuid,
    ip_address   varchar(45),
    outcome      varchar(20) NOT NULL,
    new_device   boolean     NOT NULL DEFAULT false,
    answer       varchar(10),
    created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX sign_ins_user_idx ON sign_ins (user_id, created_at DESC);

-- Somebody else knows this PIN. It opens nothing until the customer has chosen another one.
ALTER TABLE user_credentials ADD COLUMN exposed boolean NOT NULL DEFAULT false;

-- A browser that asks to be let in from the app. user_id is empty while nobody has scanned the code.
CREATE TABLE web_sign_ins (
    id           uuid PRIMARY KEY,
    user_id      uuid REFERENCES users (id),
    secret_hash  varchar(64) NOT NULL,
    browser      varchar(60),
    ip_address   varchar(45),
    status       varchar(20) NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    expires_at   timestamptz NOT NULL
);
CREATE INDEX web_sign_ins_user_idx ON web_sign_ins (user_id, created_at DESC);
