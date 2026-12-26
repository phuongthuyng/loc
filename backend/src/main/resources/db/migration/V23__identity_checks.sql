-- Codes sent to a phone number. After the right code, proof_hash stands for "owns this number" for a short time.
CREATE TABLE phone_codes (
    id              uuid PRIMARY KEY,
    phone           varchar(15) NOT NULL,
    purpose         varchar(20) NOT NULL,
    code_encrypted  text        NOT NULL,
    status          varchar(20) NOT NULL DEFAULT 'WAITING',
    failed_count    int         NOT NULL DEFAULT 0,
    proof_hash      varchar(64) UNIQUE,
    face_matched    boolean     NOT NULL DEFAULT false,
    created_at      timestamptz NOT NULL DEFAULT now(),
    changed_at      timestamptz NOT NULL DEFAULT now(),
    expires_at      timestamptz NOT NULL
);
CREATE INDEX phone_codes_phone_idx ON phone_codes (phone, created_at DESC);

-- user_id is empty until the account is opened. A check that employees asked for has no card yet.
CREATE TABLE identity_checks (
    id                 uuid PRIMARY KEY,
    reference          varchar(30) NOT NULL UNIQUE,
    phone              varchar(15) NOT NULL,
    user_id            uuid REFERENCES users (id),
    status             varchar(20) NOT NULL,
    reason             varchar(30),
    full_name          varchar(100),
    birth_date         date,
    address            varchar(200),
    card_no_encrypted  text,
    card_no_hash       varchar(64),
    card_expires_on    date,
    face_score         int,
    watchlisted        boolean     NOT NULL DEFAULT false,
    device_id          uuid,
    note               varchar(500),
    created_at         timestamptz NOT NULL DEFAULT now(),
    decided_at         timestamptz,
    decided_by         uuid REFERENCES staff_users (id)
);
CREATE INDEX identity_checks_phone_idx ON identity_checks (phone, created_at DESC);
CREATE INDEX identity_checks_user_idx ON identity_checks (user_id, created_at DESC);
CREATE INDEX identity_checks_card_idx ON identity_checks (card_no_hash);
CREATE INDEX identity_checks_waiting_idx ON identity_checks (created_at) WHERE status = 'IN_REVIEW';

CREATE TABLE identity_photos (
    check_id           uuid        NOT NULL REFERENCES identity_checks (id),
    kind               varchar(10) NOT NULL,
    content_encrypted  text        NOT NULL,
    PRIMARY KEY (check_id, kind)
);

ALTER TABLE users ADD COLUMN email varchar(100);
ALTER TABLE users ADD COLUMN address varchar(200);
