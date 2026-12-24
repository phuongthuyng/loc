CREATE TABLE approvals (
    id             uuid PRIMARY KEY,
    action         varchar(40)  NOT NULL,
    target_type    varchar(30)  NOT NULL,
    target_id      uuid         NOT NULL,
    details        jsonb        NOT NULL,
    reason         varchar(500) NOT NULL,
    status         varchar(20)  NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    requested_by   uuid         NOT NULL REFERENCES staff_users (id),
    decided_by     uuid REFERENCES staff_users (id),
    decision_note  varchar(500),
    created_at     timestamptz  NOT NULL DEFAULT now(),
    decided_at     timestamptz,
    CHECK (status = 'WITHDRAWN' OR decided_by <> requested_by),
    CHECK ((status = 'PENDING') = (decided_by IS NULL))
);
CREATE UNIQUE INDEX approvals_one_pending_idx ON approvals (target_type, target_id) WHERE status = 'PENDING';
CREATE INDEX approvals_status_idx ON approvals (status, created_at DESC);
