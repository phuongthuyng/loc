CREATE TABLE disputes (
    id              uuid PRIMARY KEY,
    transaction_id  uuid         NOT NULL REFERENCES transactions (id),
    user_id         uuid         NOT NULL REFERENCES users (id),
    reason          varchar(30)  NOT NULL CHECK (reason IN ('WRONG_RECEIVER', 'NOT_ME', 'NOT_RECEIVED', 'OTHER')),
    status          varchar(20)  NOT NULL CHECK (status IN
        ('OPEN', 'UNDER_REVIEW', 'EVIDENCE_REQUIRED', 'WAITING_APPROVAL', 'RESOLVED', 'CLOSED')),
    outcome         varchar(20) CHECK (outcome IN ('REVERSED', 'REJECTED')),
    assigned_to     uuid REFERENCES staff_users (id),
    -- The end of the current step: for evidence, or for the customer to disagree.
    due_at          timestamptz,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now()
);
-- One open question per transfer.
CREATE UNIQUE INDEX disputes_active_idx ON disputes (transaction_id) WHERE status <> 'CLOSED';
CREATE INDEX disputes_user_idx ON disputes (user_id, created_at DESC);
CREATE INDEX disputes_due_idx ON disputes (due_at) WHERE due_at IS NOT NULL;

CREATE TABLE dispute_messages (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    dispute_id  uuid          NOT NULL REFERENCES disputes (id),
    author      varchar(10)   NOT NULL CHECK (author IN ('CUSTOMER', 'STAFF', 'SYSTEM')),
    staff_id    uuid REFERENCES staff_users (id),
    status      varchar(20)   NOT NULL,
    text        varchar(1000) NOT NULL,
    created_at  timestamptz   NOT NULL DEFAULT now()
);
CREATE INDEX dispute_messages_idx ON dispute_messages (dispute_id, id);
