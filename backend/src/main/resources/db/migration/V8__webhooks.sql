CREATE TABLE webhook_endpoints (
    id                uuid PRIMARY KEY,
    merchant_id       uuid         NOT NULL UNIQUE REFERENCES merchants (id),
    url               varchar(500) NOT NULL,
    secret_encrypted  varchar(255) NOT NULL,
    status            varchar(20)  NOT NULL CHECK (status IN ('ACTIVE', 'DISABLED')),
    failing_since     timestamptz,
    -- One worker sends to a shop at a time. The time limit frees the shop if that worker dies.
    busy_until        timestamptz  NOT NULL DEFAULT now(),
    created_at        timestamptz  NOT NULL DEFAULT now()
);

-- The id is the id of the event, so an event that is read twice is planned once.
CREATE TABLE webhook_messages (
    id               uuid PRIMARY KEY,
    seq              bigint GENERATED ALWAYS AS IDENTITY,
    endpoint_id      uuid        NOT NULL REFERENCES webhook_endpoints (id),
    event_type       varchar(50) NOT NULL,
    body             text        NOT NULL,
    status           varchar(20) NOT NULL CHECK (status IN ('PENDING', 'RETRYING', 'DELIVERED', 'EXHAUSTED')),
    attempt_count    int         NOT NULL DEFAULT 0,
    next_attempt_at  timestamptz NOT NULL DEFAULT now(),
    created_at       timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX webhook_messages_due_idx ON webhook_messages (endpoint_id, seq) WHERE status IN ('PENDING', 'RETRYING');
CREATE INDEX webhook_messages_latest_idx ON webhook_messages (endpoint_id, seq DESC);

CREATE TABLE webhook_deliveries (
    id             uuid PRIMARY KEY,
    message_id     uuid        NOT NULL REFERENCES webhook_messages (id),
    attempt_no     int         NOT NULL,
    response_code  int,
    error          varchar(200),
    duration_ms    int         NOT NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    UNIQUE (message_id, attempt_no)
);
