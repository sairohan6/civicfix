-- As many issues around Hyderabad as :issues says, always the same ones. Only for the load test database: see run.mjs.
-- Every "random" value is a hash of the row number and a name, so the plan or the order never changes it.
-- Only the dates move, because they count back from today.
\set ON_ERROR_STOP on
BEGIN;

CREATE FUNCTION pg_temp.r(i bigint, name text) RETURNS float8 LANGUAGE sql IMMUTABLE AS
  $$ SELECT ((hashint8extended(i, hashtext(name)) & 4503599627370495) + 0.5) / 4503599627370496.0 $$;
-- The same, but bell-shaped around 0.
CREATE FUNCTION pg_temp.bell(i bigint, name text) RETURNS float8 LANGUAGE sql IMMUTABLE AS
  $$ SELECT sqrt(-2 * ln(pg_temp.r(i, name || 'a'))) * cos(2 * pi() * pg_temp.r(i, name || 'b')) $$;

INSERT INTO app_user (id, email, password_hash, full_name, role) OVERRIDING SYSTEM VALUE
SELECT 1000000 + i, 'citizen' || i || '@load.invalid', 'none', 'Citizen ' || i, 'CITIZEN' FROM generate_series(1, 20000) i;
INSERT INTO app_user (id, email, password_hash, full_name, role, department_id) OVERRIDING SYSTEM VALUE
SELECT 2000000 + d.id * 100 + i, 'worker' || d.id || '.' || i || '@load.invalid', 'none', 'Worker ' || i, 'WORKER', d.id
FROM department d, generate_series(1, 10) i;

-- Sixty busy places. The first ones get far more reports than the last.
CREATE TEMP TABLE place AS
SELECT i, 17.30 + 0.22 * pg_temp.r(i, 'lat') AS lat, 78.34 + 0.24 * pg_temp.r(i, 'lng') AS lng FROM generate_series(0, 59) i;

CREATE TEMP TABLE kind AS
SELECT id, department_id, sla_hours,
       sum(share) OVER (ORDER BY id) - share AS from_share, sum(share) OVER (ORDER BY id) AS to_share
FROM category JOIN (VALUES
  ('Uncollected garbage', 0.30), ('Pothole or damaged road', 0.22), ('Broken street light', 0.15),
  ('Blocked drain or sewage', 0.13), ('Water leak', 0.12), ('Fallen tree or branch', 0.04),
  ('Exposed or damaged wiring', 0.04)) AS s (name, share) USING (name);

CREATE TEMP TABLE draft AS
WITH base AS (
  SELECT i, pg_temp.r(i, 'status') AS s, 730 * pg_temp.r(i, 'age') AS age_days,
         pg_temp.r(i, 'spread') < 0.25 AS anywhere,
         floor(60 * pg_temp.r(i, 'place') ^ 2)::int AS place, pg_temp.r(i, 'kind') AS k
  FROM generate_series(1, :issues) i
), placed AS (
  SELECT b.i, b.s, b.age_days, kind.id AS category_id, kind.department_id, kind.sla_hours,
         now() - make_interval(secs => b.age_days * 86400) AS created_at,
         CASE WHEN anywhere THEN 17.20 + 0.40 * pg_temp.r(b.i, 'lat') ELSE p.lat + 0.006 * pg_temp.bell(b.i, 'lat') END AS lat,
         CASE WHEN anywhere THEN 78.25 + 0.40 * pg_temp.r(b.i, 'lng') ELSE p.lng + 0.006 * pg_temp.bell(b.i, 'lng') END AS lng,
         -- The newer, the more likely that nobody has finished it.
         CASE WHEN age_days < 3 THEN 0.9 WHEN age_days < 14 THEN 0.6 WHEN age_days < 60 THEN 0.3 ELSE 0.05 END AS open_share
  FROM base b JOIN place p ON p.i = b.place JOIN kind ON b.k >= from_share AND b.k < to_share
)
SELECT *, CASE
    WHEN i % 25 = 0 THEN 'MERGED'
    WHEN s < open_share * 0.40 THEN 'REPORTED'
    WHEN s < open_share * 0.60 THEN 'UNDER_REVIEW'
    WHEN s < open_share * 0.80 THEN 'ASSIGNED'
    WHEN s < open_share * 0.92 THEN 'IN_PROGRESS'
    WHEN s < open_share THEN 'RESOLVED'
    WHEN s < open_share + (1 - open_share) * 0.07 THEN 'REJECTED'
    WHEN s < open_share + (1 - open_share) * 0.70 THEN 'CITIZEN_VERIFIED'
    ELSE 'UNVERIFIED' END AS outcome,
  least(now() - interval '1 hour',
        created_at + make_interval(secs => sla_hours * 3600 * 0.7 * exp(0.6 * pg_temp.bell(i, 'speed')))) AS fixed_at
FROM placed;

INSERT INTO civic_issue (id, category_id, department_id, location, status, closure_reason, severity,
                         resolution_round, merged_into_id, due_at, resolved_at, closed_at, created_at)
OVERRIDING SYSTEM VALUE
SELECT i, category_id, department_id, ST_SetSRID(ST_MakePoint(lng, lat), 4326)::geography,
       CASE WHEN outcome IN ('MERGED', 'CITIZEN_VERIFIED', 'UNVERIFIED') THEN 'CLOSED' ELSE outcome END,
       CASE WHEN outcome IN ('MERGED', 'CITIZEN_VERIFIED', 'UNVERIFIED') THEN outcome END,
       CASE WHEN outcome = 'REPORTED' THEN 2 ELSE 1 + floor(4 * pg_temp.r(i, 'severity'))::int END,
       CASE WHEN outcome IN ('RESOLVED', 'CITIZEN_VERIFIED', 'UNVERIFIED') THEN 1 ELSE 0 END,
       CASE WHEN outcome = 'MERGED' THEN i - 1 END,
       created_at + make_interval(hours => sla_hours),
       CASE WHEN outcome = 'RESOLVED' THEN greatest(created_at, now() - interval '5 days' * pg_temp.r(i, 'wait'))
            WHEN outcome IN ('CITIZEN_VERIFIED', 'UNVERIFIED') THEN greatest(created_at, fixed_at) END,
       CASE WHEN outcome = 'MERGED' THEN created_at
            WHEN outcome IN ('CITIZEN_VERIFIED', 'UNVERIFIED') THEN least(now(), greatest(created_at, fixed_at) + interval '7 days') END,
       created_at
FROM draft;

-- Most issues have one report, a few have up to eight. A merged issue has none: they moved away.
INSERT INTO report (issue_id, reporter_id, description, location, gps_accuracy_m, idempotency_key, created_at)
SELECT i, 1000001 + (floor(20000 * pg_temp.r(i, 'who'))::int + n * 37) % 20000, 'House ' || 1 + (i * 7 + n) % 9999 || ', street ' || 1 + i % 4999 || '. ' ||
         (ARRAY['It smells and people walk around it.', 'Dangerous at night.', 'It has been like this for weeks.', 'Children pass here every day.'])[1 + i % 4],
       ST_SetSRID(ST_MakePoint(lng, lat), 4326)::geography, 5 + 20 * pg_temp.r(i, 'gps'),
       md5(i || ':' || n)::uuid, created_at + make_interval(mins => n * 90)
FROM draft, generate_series(0, floor(8 * pg_temp.r(i, 'people') ^ 6)::int) n
WHERE outcome <> 'MERGED'
ORDER BY i, n;

-- Photo rows without files: the measured requests never open one.
INSERT INTO image (issue_id, report_id, uploaded_by, kind, storage_key, is_public, created_at)
SELECT issue_id, id, reporter_id, 'REPORT', 'load/' || id, pg_temp.r(id, 'approved') < 0.6, created_at FROM report;
INSERT INTO image (issue_id, uploaded_by, kind, storage_key, is_public, resolution_round, created_at)
SELECT id, 2000001 + department_id * 100, 'AFTER', 'load/after/' || id, pg_temp.r(id, 'after') < 0.6, 1, resolved_at
FROM civic_issue WHERE resolution_round = 1;

INSERT INTO assignment (issue_id, worker_id, assigned_by, assigned_at, ended_at)
SELECT id, 2000000 + department_id * 100 + 1 + floor(10 * pg_temp.r(id, 'worker'))::int,
       2000001 + department_id * 100, created_at, resolved_at
FROM civic_issue WHERE status IN ('ASSIGNED', 'IN_PROGRESS') OR resolution_round = 1;

INSERT INTO status_history (issue_id, from_status, to_status, created_at)
SELECT id, NULL, 'REPORTED', created_at FROM civic_issue
UNION ALL
SELECT id, 'REPORTED', status, coalesce(closed_at, resolved_at, created_at) FROM civic_issue WHERE status <> 'REPORTED';

-- The app would send these notices by itself, 50 at a time. For a million issues that takes an hour.
INSERT INTO escalation (issue_id, round, level, reason, created_at)
SELECT i.id, i.reopen_count, level, 'OVERDUE', i.due_at
FROM civic_issue i JOIN category c ON c.id = i.category_id, generate_series(1, 2) level
WHERE i.status IN ('REPORTED', 'UNDER_REVIEW', 'ASSIGNED', 'IN_PROGRESS')
  AND i.due_at + make_interval(hours => c.sla_hours * (level - 1)) <= now();

SELECT setval(pg_get_serial_sequence('civic_issue', 'id'), :issues);
SELECT setval(pg_get_serial_sequence('app_user', 'id'), 3000000);
COMMIT;
