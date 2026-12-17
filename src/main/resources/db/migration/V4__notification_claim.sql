-- Set while an instance is sending the reminder. A claim older than the lease belongs to a crashed run.
ALTER TABLE notifications ADD COLUMN claimed_at TIMESTAMPTZ;
