-- After-photos and dispute photos belong to one attempt at fixing the issue.
ALTER TABLE image ADD COLUMN resolution_round int;
ALTER TABLE image ADD CONSTRAINT ck_image_round
  CHECK ((kind IN ('AFTER', 'DISPUTE')) = (resolution_round IS NOT NULL));

-- The regular search for issues whose confirmation window has ended.
CREATE INDEX ix_issue_awaiting ON civic_issue (resolved_at) WHERE status = 'RESOLVED';
