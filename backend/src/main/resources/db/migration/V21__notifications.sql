CREATE TABLE notifications (
    id          uuid PRIMARY KEY,
    user_id     uuid         NOT NULL REFERENCES users (id),
    category    varchar(20)  NOT NULL,
    source      varchar(80)  NOT NULL,
    title       varchar(120) NOT NULL,
    body        varchar(300),
    link        varchar(120),
    created_at  timestamptz  NOT NULL DEFAULT now(),
    read_at     timestamptz,
    -- An event that arrives twice tells the customer once.
    UNIQUE (user_id, source)
);
CREATE INDEX notifications_user_idx ON notifications (user_id, created_at DESC);
CREATE INDEX notifications_unread_idx ON notifications (user_id) WHERE read_at IS NULL;

-- One row per category that the customer turned off.
CREATE TABLE muted_notifications (
    user_id   uuid        NOT NULL REFERENCES users (id),
    category  varchar(20) NOT NULL,
    PRIMARY KEY (user_id, category)
);
