-- People a customer pays often. The name is the one the bank gave, never what the customer typed.
CREATE TABLE recipients (
    id          uuid PRIMARY KEY,
    user_id     uuid         NOT NULL REFERENCES users (id),
    bank        varchar(10)  NOT NULL,
    account_no  varchar(19)  NOT NULL,
    name        varchar(100) NOT NULL,
    nickname    varchar(50),
    favourite   boolean      NOT NULL DEFAULT false,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    UNIQUE (user_id, bank, account_no)
);

CREATE TABLE recipient_changes (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recipient_id  uuid        NOT NULL REFERENCES recipients (id) ON DELETE CASCADE,
    action        varchar(20) NOT NULL,
    device        varchar(60),
    created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX recipient_changes_idx ON recipient_changes (recipient_id, id);
