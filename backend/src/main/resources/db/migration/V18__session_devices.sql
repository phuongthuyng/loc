-- What the customer sees in the list of signed-in devices. The mobile app also sends an id that stays the same on one phone.
ALTER TABLE sessions
    ADD COLUMN device_name varchar(60),
    ADD COLUMN device_id   uuid;
CREATE INDEX sessions_active_idx ON sessions (user_id) WHERE revoked_at IS NULL;
