-- Each of these was missing in a measurement with a million issues. See docs/PERFORMANCE.md.

-- "My reports" shows photos by report. Without this it read every photo row there is.
CREATE INDEX ix_image_report ON image (report_id) WHERE report_id IS NOT NULL;

-- The queue without a status filter, in its two usual orders. PostgreSQL walks along the index and stops
-- after one page. The included columns let it skip rows of other departments without opening them.
CREATE INDEX ix_issue_priority ON civic_issue (priority_score DESC, id DESC) INCLUDE (department_id, status);
CREATE INDEX ix_issue_created ON civic_issue (created_at DESC, id DESC) INCLUDE (department_id, status);

-- The map opens with unfinished issues. They are a small part of all, so they get an index of their own.
CREATE INDEX ix_issue_unfinished_flat ON civic_issue USING gist ((location::geometry))
  WHERE status IN ('REPORTED', 'UNDER_REVIEW', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED');

-- Super admins look at all departments, and an index that starts with the department cannot help them.
DROP INDEX ix_issue_queue;
CREATE INDEX ix_issue_queue ON civic_issue (status, department_id, priority_score DESC);
