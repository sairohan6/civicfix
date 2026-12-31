-- When a token was swapped for a new one. Empty if it ended for another reason, such as signing out.
ALTER TABLE refresh_token ADD COLUMN replaced_at timestamptz;
