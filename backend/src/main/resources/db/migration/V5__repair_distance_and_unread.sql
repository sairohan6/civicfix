-- How far from the issue the worker was when adding the after-photos, and how sure the phone was.
-- Only the distance is kept, not where the worker was. Null means the location was not shared.
ALTER TABLE image ADD COLUMN sent_from_m int;
ALTER TABLE image ADD COLUMN sent_from_accuracy_m int;

-- Every open tab asks for the unread count every 30 seconds.
CREATE INDEX ix_notification_unread ON notification (user_id) WHERE read_at IS NULL;
