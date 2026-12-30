CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE department (
  id    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name  text NOT NULL UNIQUE
);

CREATE TABLE app_user (
  id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  email          text NOT NULL,
  password_hash  text NOT NULL,
  full_name      text NOT NULL,
  role           text NOT NULL CHECK (role IN ('CITIZEN','WORKER','DEPT_ADMIN','SUPER_ADMIN')),
  department_id  bigint REFERENCES department(id),
  available      boolean NOT NULL DEFAULT true,
  enabled        boolean NOT NULL DEFAULT true,
  created_at     timestamptz NOT NULL DEFAULT now(),
  CHECK ((role IN ('WORKER','DEPT_ADMIN')) = (department_id IS NOT NULL))
);
CREATE UNIQUE INDEX ux_user_email ON app_user (lower(email));

CREATE TABLE refresh_token (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id     bigint NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
  token_hash  text NOT NULL UNIQUE,
  expires_at  timestamptz NOT NULL,
  revoked_at  timestamptz
);
CREATE INDEX ix_refresh_user ON refresh_token (user_id);

CREATE TABLE category (
  id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name                text NOT NULL UNIQUE,
  department_id       bigint NOT NULL REFERENCES department(id),
  duplicate_radius_m  int NOT NULL CHECK (duplicate_radius_m BETWEEN 5 AND 500),
  sla_hours           int NOT NULL CHECK (sla_hours > 0),
  safety_weight       numeric(3,2) NOT NULL CHECK (safety_weight BETWEEN 0 AND 1)
);

CREATE TABLE civic_issue (
  id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  category_id         bigint NOT NULL REFERENCES category(id),
  department_id       bigint NOT NULL REFERENCES department(id),
  location            geography(Point,4326) NOT NULL,
  status              text NOT NULL DEFAULT 'REPORTED'
    CHECK (status IN ('REPORTED','UNDER_REVIEW','ASSIGNED','IN_PROGRESS','RESOLVED','CLOSED','REJECTED')),
  closure_reason      text CHECK (closure_reason IN ('CITIZEN_VERIFIED','UNVERIFIED','MERGED')),
  severity            smallint NOT NULL DEFAULT 2 CHECK (severity BETWEEN 1 AND 4),
  priority_score      numeric(5,2) NOT NULL DEFAULT 0,
  priority_breakdown  jsonb NOT NULL DEFAULT '{}',
  resolution_round    int NOT NULL DEFAULT 0,
  reopen_count        int NOT NULL DEFAULT 0,
  merged_into_id      bigint REFERENCES civic_issue(id),
  due_at              timestamptz NOT NULL,
  resolved_at         timestamptz,
  closed_at           timestamptz,
  created_at          timestamptz NOT NULL DEFAULT now(),
  version             bigint NOT NULL DEFAULT 0,
  CHECK ((status = 'CLOSED') = (closure_reason IS NOT NULL)),
  CHECK ((closure_reason IS NOT DISTINCT FROM 'MERGED') = (merged_into_id IS NOT NULL)),
  CHECK (merged_into_id IS DISTINCT FROM id)
);
CREATE INDEX ix_issue_location ON civic_issue USING gist (location);
CREATE INDEX ix_issue_queue ON civic_issue (department_id, status, priority_score DESC);
CREATE INDEX ix_issue_due ON civic_issue (due_at)
  WHERE status IN ('REPORTED','UNDER_REVIEW','ASSIGNED','IN_PROGRESS');

CREATE TABLE report (
  id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  issue_id         bigint NOT NULL REFERENCES civic_issue(id),
  reporter_id      bigint NOT NULL REFERENCES app_user(id),
  description      text NOT NULL CHECK (char_length(description) BETWEEN 10 AND 2000),
  location         geography(Point,4326) NOT NULL,
  gps_accuracy_m   real,
  idempotency_key  uuid NOT NULL,
  created_at       timestamptz NOT NULL DEFAULT now(),
  UNIQUE (reporter_id, idempotency_key)
);
CREATE INDEX ix_report_issue ON report (issue_id);

CREATE TABLE assignment (
  id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  issue_id     bigint NOT NULL REFERENCES civic_issue(id),
  worker_id    bigint NOT NULL REFERENCES app_user(id),
  assigned_by  bigint NOT NULL REFERENCES app_user(id),
  assigned_at  timestamptz NOT NULL DEFAULT now(),
  ended_at     timestamptz
);
CREATE UNIQUE INDEX ux_one_active_assignment ON assignment (issue_id) WHERE ended_at IS NULL;
CREATE INDEX ix_assignment_worker ON assignment (worker_id) WHERE ended_at IS NULL;

CREATE TABLE image (
  id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  issue_id     bigint NOT NULL REFERENCES civic_issue(id),
  report_id    bigint REFERENCES report(id),
  uploaded_by  bigint NOT NULL REFERENCES app_user(id),
  kind         text NOT NULL CHECK (kind IN ('REPORT','BEFORE','AFTER','DISPUTE')),
  storage_key  text NOT NULL UNIQUE,
  is_public    boolean NOT NULL DEFAULT false,
  created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_image_issue ON image (issue_id);

CREATE TABLE status_history (
  id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  issue_id     bigint NOT NULL REFERENCES civic_issue(id),
  from_status  text,
  to_status    text NOT NULL,
  actor_id     bigint REFERENCES app_user(id),
  note         text,
  created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_history_issue ON status_history (issue_id, created_at);

CREATE TABLE verification (
  id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  issue_id          bigint NOT NULL REFERENCES civic_issue(id),
  citizen_id        bigint NOT NULL REFERENCES app_user(id),
  resolution_round  int NOT NULL,
  confirmed         boolean NOT NULL,
  comment           text,
  created_at        timestamptz NOT NULL DEFAULT now(),
  UNIQUE (issue_id, citizen_id, resolution_round)
);

CREATE TABLE escalation (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  issue_id    bigint NOT NULL REFERENCES civic_issue(id),
  round       int NOT NULL,
  level       smallint NOT NULL CHECK (level IN (1,2)),
  reason      text NOT NULL CHECK (reason IN ('OVERDUE','REOPENED')),
  created_at  timestamptz NOT NULL DEFAULT now(),
  UNIQUE (issue_id, round, level, reason)
);

CREATE TABLE notification (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id     bigint NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
  issue_id    bigint REFERENCES civic_issue(id),
  type        text NOT NULL,
  message     text NOT NULL,
  read_at     timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_notification_user ON notification (user_id, created_at DESC);
