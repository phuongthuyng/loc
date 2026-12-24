-- Callbacks now also belong to payments and refunds, so an event keeps the reference instead of one foreign key.
ALTER TABLE provider_events ADD COLUMN reference varchar(64);
UPDATE provider_events e SET reference = t.reference FROM transactions t WHERE t.id = e.transaction_id;
ALTER TABLE provider_events DROP COLUMN transaction_id;
CREATE INDEX provider_events_reference_idx ON provider_events (reference);
