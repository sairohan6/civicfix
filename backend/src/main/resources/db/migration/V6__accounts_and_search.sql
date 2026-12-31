-- Part of every access token. Raising it ends all sessions of the user at once.
ALTER TABLE app_user ADD COLUMN session_version int NOT NULL DEFAULT 0;

-- Nothing ever set it. A worker who should get no tasks is disabled or gets another role.
ALTER TABLE app_user DROP COLUMN available;

-- Failed sign-ins, shared by all copies of the application. The key is a hash: no email or IP address.
CREATE TABLE login_attempt (
  key       text PRIMARY KEY,
  failures  int NOT NULL,
  ends_at   timestamptz NOT NULL
);

-- Admins search the words of reports.
CREATE INDEX ix_report_words ON report USING gin (to_tsvector('simple', description));
