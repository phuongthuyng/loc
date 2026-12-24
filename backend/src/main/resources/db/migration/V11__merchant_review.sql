ALTER TABLE merchants
    ADD COLUMN tax_code varchar(14),
    ADD COLUMN representative varchar(100),
    ADD COLUMN review_note varchar(500),
    ADD COLUMN payout_bank varchar(10),
    ADD COLUMN payout_account_no varchar(19),
    ADD COLUMN payout_account_name varchar(100),
    ADD CHECK (num_nonnulls(payout_bank, payout_account_no, payout_account_name) IN (0, 3)),
    DROP CONSTRAINT merchants_status_check,
    ADD CONSTRAINT merchants_status_check
        CHECK (status IN ('PENDING_REVIEW', 'CHANGES_REQUESTED', 'REJECTED', 'ACTIVE', 'SUSPENDED'));
CREATE INDEX merchants_status_idx ON merchants (status, created_at);
