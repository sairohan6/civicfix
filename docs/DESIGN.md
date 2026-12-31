# CivicFix: Design

Status: version 1, built. It runs locally; nobody operates it as a service. This document decides scope and architecture. If code and this document disagree, fix one of them in the same commit.

## 1. Project analysis

CivicFix takes location-tagged reports of civic problems, groups reports about the same physical problem into one issue, routes the issue to a worker, and does not count it as fixed until the people who reported it have had a chance to confirm or dispute the fix.

The original spec is strong on modules but has four gaps that affect the design:

| Gap in the spec | Decision |
|---|---|
| Status, assignment and priority sit on the *complaint*, but duplicates share an underlying *issue*. Ten reports of one pothole would have ten statuses. | Status, priority and assignment live on `civic_issue`. A `report` is one citizen's immutable account of it. |
| "Citizen verified" does not say which citizen when an issue has many reporters, or what happens if nobody replies. | Rules in section 9. |
| No operator is named, and no municipal integration exists. | CivicFix is a complete project to run on your own computer, with optional demo data. It is not deployed (section 2). |
| Priority counts both "affected citizens" and "duplicate reports", which are almost the same number. | One signal: distinct reporters. |

## 2. Problem validation and existing solutions

- Hyderabad already has an official app. GHMC launched [MyCURE](https://telanganatoday.com/ghmc-launches-mycure-app-for-faster-civic-grievance-redressal) in February 2026 with complaint filing and tracking.
- Filing is not the weak point; closure is. Residents have alleged that complaints get [marked resolved with no work done](https://www.deccanchronicle.com/southern-states/telangana/civic-officials-close-complaints-without-resolution-1946755). Similar allegations exist [in Pune](https://www.freepressjournal.in/pune/pune-pmc-care-complaints-closed-without-action-allege-citizens).
- Location-based duplicate suggestion is not new. [FixMyStreet](https://www.mysociety.org/2019/04/24/stop-right-there-thats-already-been-reported/), which is open source, prompts users with nearby open reports in the same category.
- Citizen feedback on closure has been tried too: [Bengaluru's Sahaaya 2.0](https://www.deccanherald.com/amp/story/india%2Fkarnataka%2Fbengaluru%2Fsahaaya-2-0-s-double-escalation-feature-plugs-no-resolution-gap-2873920) let citizens escalate unresolved complaints twice.

**What this means:** do not claim that CivicFix invented any single feature, and do not pitch it as a replacement for a municipal app.

**Where it runs:** on your own computer, with Docker. There is no hosted version and there are no real users. If someone wants to operate it, a college campus or gated community is a good first place: it has a real maintenance team, a small area, and an administrator who can say yes.

## 3. Proposed solution and differentiators

1. **Closure that has to be earned.** Closing needs an after-photo and a verification window. An issue nobody confirmed is closed as `UNVERIFIED` and reported separately, never blended into the success rate.
2. **Reports and issues are separate records.** Merging never destroys a citizen's report, and every reporter follows the same issue.
3. **Explainable priority.** Each score is stored with its breakdown, so an admin can see why one issue outranks another.

Headline metric: **verified resolution rate** = issues closed as `CITIZEN_VERIFIED` / all issues closed as `CITIZEN_VERIFIED` or `UNVERIFIED`.

## 4. Requirements

### Functional (MVP)

- F1 Register, log in, refresh, log out.
- F2 Submit a report with category, description, 1 to 3 photos and a location that can be corrected on the map.
- F3 Before submission, show nearby open issues of the same category and let the citizen join one. Issues of other categories within 15 m are shown as a hint.
- F4 Department admins review, reject with a reason, merge, assign and reassign.
- F5 Workers see their tasks, start work, and resolve with an after-photo.
- F6 Reporters confirm or dispute a resolution.
- F7 Every status change is recorded and shown as a timeline.
- F8 In-app notifications; overdue issues escalate automatically.
- F9 Public map without personal data.
- F10 Admin dashboard: open, overdue, verified resolution rate, median resolution time, rejected issues, the last twelve weeks, counts by category and department.
- F11 Super admins add and edit departments and categories, and enable or disable accounts.
- F12 Admins move an issue to another department with a reason. They search and filter their queue.
- F13 People change their name and password. A new password signs out their other sessions.
- F14 Demo data for local use, off by default: invented issues in every status and an account for each role.

### Non-functional

| Area | Target |
|---|---|
| Latency | p95 under 300 ms with 1,000,000 seeded issues and 10 users who browse and report at the same time, measured on a stated machine. Measured: see `PERFORMANCE.md` |
| Correctness | No lost transitions or double assignment under concurrent requests, proven by tests |
| Privacy | Public endpoints never return reporter identity; image metadata is stripped |
| Recovery | One command backs up database and photos, another restores them; a restore was actually tested |
| Usability | Reporting works on a 360 px wide phone |

These are targets, not results; latency was measured, and a restore was tested by putting a backup into a second, empty installation and comparing checksums.

## 5. Roles and use cases

| Action | Citizen | Worker | Dept admin | Super admin |
|---|---|---|---|---|
| View public map | yes | yes | yes | yes |
| Submit or join an issue | yes | yes | yes | yes |
| Confirm or dispute a fix | own reported issues | no | no | no |
| Start or resolve work | no | assigned to self | no | no |
| Review, reject, merge, assign | no | no | own department | all |
| Move an issue to another department | no | no | own department | all |
| Manage workers | no | no | own department | all |
| Manage departments, categories, admins | no | no | no | yes |
| Enable or disable accounts | no | no | no | yes, except super admins |
| Change own name and password | yes | yes | yes | yes |

Self-registration always creates a citizen. Other roles are granted by an admin. "Own department" is checked in the service layer against the database; a role check alone is not enough.

**First super admin.** That person registers like any citizen, so only they know the password. Whoever runs the server puts the account's email in `FIRST_ADMIN_EMAIL` and restarts. This works only while no super admin exists, and creates no account. The alternative, a seeded account with a default password, is a common way to get broken into.

Super admins appoint department admins and workers; department admins appoint workers of their own department. People are named by email, so admins cannot browse citizens. Super admins also see disabled accounts, because otherwise nobody could find them to enable them again. Nobody can create, change or disable a super admin through the app.

## 6. Architecture

A modular monolith: one Spring Boot application, one PostgreSQL database, one React app. Merging, assigning and closing each touch several tables, and a single transaction makes them safe. Splitting services would replace that with distributed coordination for no benefit at this size.

```mermaid
flowchart LR
  subgraph Client
    UI[React app]
  end
  subgraph App[Spring Boot application]
    AUTH[identity]
    REP[report]
    ISS[issue]
    WRK[workforce]
    NOT[notification]
    ANA[analytics]
    MED[media]
  end
  DB[(PostgreSQL and PostGIS)]
  FS[(Image storage)]
  UI -->|REST with JWT| App
  REP --> ISS
  REP --> MED
  WRK --> ISS
  ISS -->|domain events| NOT
  App --> DB
  MED --> FS
```

### Changes to the requested stack

| Requested | Decision | Reason |
|---|---|---|
| Redis | No | Login limits are rows in PostgreSQL, so two instances share them. Numbers that need every issue (dashboard, start page, wide map) are remembered in each instance for at most a minute. Measured with 1,000,000 issues: the processor is the limit, which Redis would not change. |
| WebSockets | Defer; poll every 30 s | Status changes over hours, not milliseconds. |
| Python and OpenCV | Defer | Needs labelled data the project does not have yet. |
| JavaScript or TypeScript | TypeScript | API types catch contract mistakes early. |
| Everything else | Keep | |

Versions: Java 21, Spring Boot 4.1.x, current stable PostgreSQL with a matching PostGIS image. Confirm the latest patch when scaffolding.

### Backend packages

Package by feature, then by layer:

```
com.civicfix
  common/        errors, security config, paging, clock
  identity/      users, tokens
  report/        submission, nearby suggestions
  issue/         lifecycle, history, priority, escalation job
  workforce/     departments, workers, assignments
  review/        admin queue, issue details, merge; sits above the modules it combines
  media/         validation, metadata stripping, storage
  verification/  confirming or disputing a repair, automatic closing
  publicmap/     the public map and issue page, with approved photos
  notification/  in-app messages; listens to events of the modules above
  analytics/     read-only queries
  demo/          optional demo data for an empty database
```

Each feature contains `api` (controllers, DTOs), `domain` (entities, rules) and `data` (repositories). A module calls another module's service, never its repository.

### Frontend folders

```
src/
  api/         axios client, typed calls
  auth/        session, route guards
  features/    landing, home, report, issue, map, worker, admin, account, notifications, errors
  components/  shared UI
  brand/       logo
  routes.tsx
```

- **Pages load on demand.** Each area is its own file, so a citizen never downloads the admin pages or, before opening a map, the map library.
- **Report draft.** The answers are kept in `localStorage` and the photos in IndexedDB, per account, with the idempotency key. A reload or a lost connection keeps them, and sending again cannot create a second report. Sending or signing out deletes them.
- **Map.** Up to 500 issues are sent as pins, and the browser groups the ones that would overlap (`supercluster`). Above that the server sends counts per grid cell, so the answer stays small.
- **Area search.** OpenStreetMap's Nominatim, only when the form is submitted and never while typing, as its rules ask. The words searched for go to that service; nothing else does.
- **Dark mode.** A small script sets the theme before the first paint. OpenStreetMap has no dark tiles, so the light ones are inverted.

### Authentication

- Access token: JWT, 15 minutes, kept in memory by the frontend.
- Refresh token: random value in an `HttpOnly`, `Secure`, `SameSite=Strict` cookie; only its hash is stored. It rotates on each use, and reuse of an old one revokes that user's sessions. For 30 seconds after the swap the old one still works, because a reload or a broken connection can lose the answer with the new one. Signing out ends that at once.
- Ending sessions at once: the access token carries the account's `session_version`, and every request compares it with the database. Disabling an account or changing the password raises the number, so older tokens stop working immediately and not after 15 minutes. The price is one lookup by primary key per signed-in request.
- Failed logins: counted in the database per account and address and per address, so all copies of the server share them. An attempt is counted before the password is checked, so many guesses at the same moment cannot slip past. Only hashes of the email and address are stored.
- New accounts: limited per address with the same counter, taken emails included, so nobody can test a list of emails.
- Passwords: BCrypt through Spring's `DelegatingPasswordEncoder`.

### Running it

- `compose.yaml` starts everything: nginx with the built frontend, the backend and the database. Only nginx has a port, and only this computer can open it. A small first container makes the database password and the token secret and keeps them in a volume, so nothing has to be written down or committed.
- `compose.demo.yaml` adds demo data and uses separate volumes. `compose.dev.yaml` is only the database, for working on the code.
- nginx sends the content security policy, and its log leaves out everything after `?`, because the nearby search has the person's position there. The database and its driver leave row contents out of error messages.
- `scripts/backup.sh` saves the database and the photos with checksums. `scripts/restore.sh` checks them, saves the present state, restores into a new database and only then swaps the names. It never deletes.
- API documentation (springdoc) runs only with the `dev` profile, which the packaged application does not use.

### Submission sequence

```mermaid
sequenceDiagram
  actor C as Citizen
  participant UI as React
  participant API as Report API
  participant DB as PostgreSQL
  C->>UI: Choose category, photo, location
  UI->>API: GET nearby issues
  API->>DB: ST_DWithin on open issues
  API-->>UI: Candidates with distance
  C->>UI: Same issue, or different
  UI->>API: POST report with Idempotency-Key
  API->>DB: Lock the squares around, then recheck nearby
  alt Joined an issue
    API->>DB: Insert report on that issue
  else New issue
    API->>DB: Insert issue and report
  end
  API->>DB: Update priority, history, notifications
  API-->>UI: 201 with issue id
```

## 7. Database

```mermaid
erDiagram
  DEPARTMENT ||--o{ APP_USER : employs
  DEPARTMENT ||--o{ CATEGORY : handles
  CATEGORY ||--o{ CIVIC_ISSUE : classifies
  DEPARTMENT ||--o{ CIVIC_ISSUE : owns
  CIVIC_ISSUE ||--|{ REPORT : "described by"
  APP_USER ||--o{ REPORT : submits
  CIVIC_ISSUE ||--o{ ASSIGNMENT : has
  APP_USER ||--o{ ASSIGNMENT : performs
  CIVIC_ISSUE ||--o{ STATUS_HISTORY : logs
  CIVIC_ISSUE ||--o{ VERIFICATION : receives
  CIVIC_ISSUE ||--o{ ESCALATION : raises
  CIVIC_ISSUE ||--o{ IMAGE : shows
  APP_USER ||--o{ NOTIFICATION : receives
  APP_USER ||--o{ REFRESH_TOKEN : holds
```

An issue is a physical problem; a report is one person's account of it. A new problem creates one issue and one report. Joining adds a report to an existing issue. Merging moves reports to the surviving issue and points the other one at it through `merged_into_id`.

The tables after all migrations, without the columns that hold only details (`backend/src/main/resources/db/migration` is exact):

```sql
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
  enabled        boolean NOT NULL DEFAULT true,
  session_version int NOT NULL DEFAULT 0,
  created_at     timestamptz NOT NULL DEFAULT now(),
  CHECK ((role IN ('WORKER','DEPT_ADMIN')) = (department_id IS NOT NULL))
);
CREATE UNIQUE INDEX ux_user_email ON app_user (lower(email));

CREATE TABLE refresh_token (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id     bigint NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
  token_hash  text NOT NULL UNIQUE,
  expires_at  timestamptz NOT NULL,
  revoked_at  timestamptz,
  replaced_at timestamptz
);
CREATE INDEX ix_refresh_user ON refresh_token (user_id);

CREATE TABLE login_attempt (
  key       text PRIMARY KEY,
  failures  int NOT NULL,
  ends_at   timestamptz NOT NULL
);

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
CREATE INDEX ix_issue_queue ON civic_issue (status, department_id, priority_score DESC);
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
CREATE INDEX ix_report_words ON report USING gin (to_tsvector('simple', description));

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
```

A `role` column replaces a roles table because the four roles are fixed and each user has one. Status changes need no separate audit table: `status_history` is append-only. Null `actor_id` means the system acted.

**Transaction boundaries.** Each of these is one transaction, including its history row and in-app notifications: submit report, merge, assign, change status, verify. Image files are written before the transaction; a daily job removes files that no row refers to.

## 8. API

Base path `/api/v1`. Errors use RFC 9457 problem details. Lists take `page`, `size` (maximum 100) and `sort`.

| Method and path | Who | Purpose |
|---|---|---|
| POST /auth/register, /auth/login | public | Create citizen; start session |
| POST /auth/refresh, /auth/logout | cookie | Rotate or revoke session. A token works once; for 30 seconds after the swap it works again, because the answer may have been lost |
| POST /account/name, /account/password | signed in | Change own name; change own password (needs the current one, ends all other sessions) |
| GET /categories | public | List categories |
| GET /issues/nearby?lat&lng&categoryId | signed in | `sameCategory`: duplicate candidates. `otherCategories`: a hint, within 15 m |
| POST /reports | signed in | Multipart. Optional `joinIssueId`, or `seenIssueIds` for nearby issues that are different; needs `Idempotency-Key`. 409 with `candidates` if an unseen issue is nearby |
| GET /reports/mine, /reports/mine/{issueId} | signed in | Own reports with issue status; own reports of one issue |
| GET /images/{id} | uploader, issue's admins, its current worker; after-photos also its reporters | One private photo |
| GET /public/photos/{id} | public | One approved photo of an issue that is on the public map |
| GET /public/issues?bbox&category&status | public | Map data: no identities or descriptions, only approved photos, and points rounded to about 11 m. Rejected and merged issues are hidden. Above 500 issues it returns the newest 20 and counts for a grid of 6 by 5 cells, so that nothing is left out silently |
| GET /public/issues/{id} | public | One issue: the same data and the dates of its steps, without notes |
| GET /public/totals | public | Open, awaiting, verified and unverified counts, for the start page |
| GET /issues/{id} | issue's admins | Details, without reporter names, and the actions its status allows |
| GET /issues/{id}/timeline | its reporters and admins | Status history, without saying who acted |
| GET /issues?status&departmentId&categoryId&severity&overdue&q | admin | Work queue, highest priority first, with the reasons for each score. `q` is an issue number or words from its reports. `totalItems` stops at 10,001, which means "more than 10,000" |
| POST /issues/{id}/review | dept admin | Accept, set severity, approve photos |
| POST /issues/{id}/photos | dept admin | Approve report photos and after-photos, in any status |
| POST /issues/{id}/reject | dept admin | Reason required |
| POST /issues/{id}/merge | dept admin | Body: `targetIssueId` |
| POST /issues/{id}/assign | dept admin | Body: `workerId`; also reassigns |
| POST /issues/{id}/transfer | dept admin | Body: `departmentId`, `reason`. Ends the active assignment and goes back to review. Category and deadline stay |
| GET /worker/tasks, /worker/tasks/{id} | worker | Own active assignments |
| POST /issues/{id}/start | assigned worker | Begin work |
| POST /issues/{id}/resolve | assigned worker | After-photo required. Optional `latitude`, `longitude`, `accuracyM` |
| GET, POST /issues/{id}/verification | reporter | The repair and its votes; confirm, or dispute with photo. Sends the `round` it judges |
| GET /notifications, GET /notifications/unread-count | signed in | Own notifications, newest first; how many are unread |
| POST /notifications/{id}/read, POST /notifications/read-all | signed in | Mark own notifications as read |
| GET /analytics/summary | admin | Dashboard numbers: own department, or all for a super admin. The rate and the median are null below 10 closed (or verified) issues |
| GET /admin/users, POST /admin/users/role | admin | Staff list; give or remove a role by email |
| POST /admin/users/enabled | super admin | Enable or disable an account by email |
| GET /admin/departments | admin | List departments |
| POST /admin/departments, PUT /admin/departments/{id} | super admin | Add or rename. Nothing is deleted, because issues use it |
| GET, POST /admin/categories, PUT /admin/categories/{id} | super admin | All settings of a category. Existing issues keep their department and deadline |

Review, reject, merge, assign and transfer also send the `version` the admin was looking at, and answer 409 if the issue has changed since.

Actions are named endpoints rather than `PATCH status`, so each has its own permission check and required fields.

## 9. Issue lifecycle

```mermaid
stateDiagram-v2
  [*] --> REPORTED
  REPORTED --> UNDER_REVIEW: admin opens
  UNDER_REVIEW --> ASSIGNED: worker assigned
  UNDER_REVIEW --> REJECTED: reason given
  ASSIGNED --> IN_PROGRESS: worker starts
  REPORTED --> UNDER_REVIEW: transferred
  ASSIGNED --> UNDER_REVIEW: transferred
  IN_PROGRESS --> UNDER_REVIEW: transferred
  IN_PROGRESS --> ASSIGNED: given to another worker
  IN_PROGRESS --> RESOLVED: after photo
  RESOLVED --> CLOSED: confirmed or window ends
  RESOLVED --> UNDER_REVIEW: disputed
  REJECTED --> UNDER_REVIEW: admin reconsiders
  CLOSED --> [*]
```

- **Verified and Reopened are events, not resting states.** The spec listed them as statuses, but nothing waits in either one. The timeline still shows both, using `closure_reason` and `reopen_count`.
- **Who answers:** distinct reporters who are citizens. Staff may report problems but not judge the work (section 5), so they are left out of the count too; otherwise a majority could be out of reach. Each person answers once per round, and the answer is final.
- **Confirm:** when more than half of them confirm the current round, close as `CITIZEN_VERIFIED`. Exactly half is not enough.
- **Dispute:** any reporter can dispute with a photo and reopen the issue immediately. The photo and comment are for the team only. The round's votes stay on record, and `due_at` is reset.
- **Repeat failure:** from the second reopening, also escalate to the super admin. This is recorded once per reopening, in the same transaction as the dispute.
- **Silence:** after 7 days without a majority, close as `UNVERIFIED`, even if some confirmed. A job checks every 10 minutes, and an answer still counts until it has run. `VERIFICATION_WINDOW` changes the 7 days.
- **Possible failed repair:** a new issue of the same category, within its radius, that arrives while a repaired one awaits confirmation stays separate. The admin sees a hint on both.
- **Nearby and joining:** an issue is suggested, and can be joined, while it is `REPORTED`, `UNDER_REVIEW`, `ASSIGNED` or `IN_PROGRESS`, within its category's radius, and once per person. Reporters vote on the fix, so the server checks this again when someone joins.
- **Other categories:** people file one problem under different categories. Open issues of other categories within 15 m are shown separately and never block sending. To join one, the citizen switches to its category.
- **Merge:** allowed before `RESOLVED`, for both issues, and also across categories. The surviving issue keeps its own category and department. The admin must be allowed to manage both issues, so merging across departments needs a super admin. The absorbed issue becomes `CLOSED` with reason `MERGED`, and its active assignment ends. Photos and votes of earlier repairs stay with the absorbed issue. This is the one direct path to `CLOSED` not shown above.
- **Transfer:** allowed before `RESOLVED`. The new department starts at `UNDER_REVIEW`, the reason goes into the history, the worker loses the task, and the new admins are notified. The deadline stays, because the citizen has been waiting since the start.
- **Recurrence:** a closed issue never reopens. A new report at the same place creates a new issue, which is what makes recurring problems visible.
- **Overdue:** past `due_at`, escalate to the department admin; at twice the SLA, to the super admin. A job checks every minute. Only open work counts, not the time an issue waits for its reporters. Each deadline is escalated once per level, and a reopened issue has a new deadline.
- **Department without an admin:** its new reports, disputes and overdue issues go to the super admins instead.

### Priority score (0 to 100)

| Signal | Weight | Value from 0 to 1 |
|---|---|---|
| Severity | 35 | (severity - 1) / 3 |
| Safety | 25 | category `safety_weight` |
| Distinct reporters | 20 | min(1, ln(n) / ln(20)) |
| Age against SLA | 20 | min(1, age / SLA) |

The logarithm means the tenth reporter adds less than the second, which limits brigading. Location importance is left out of the MVP because it needs a list of schools and hospitals; add it from OpenStreetMap data later and rebalance.

*Example:* severity 3, safety 0.8, 5 reporters, halfway to its SLA gives 23.3 + 20.0 + 10.7 + 10.0 = **64.1**.

These weights are starting guesses. To calibrate them in real use, ask admins to rank about 30 real issues by hand, compare their order with the score's using Spearman correlation, then adjust the weights and keep some issues aside to check the result. Scores are recalculated on change and hourly, because age moves on its own.

Only open issues have a score; it is 0 otherwise. Age counts from when the current deadline was set, so it starts again after a reopening. A new score does not change the issue's `version`, so it never makes an admin's open screen outdated.

### Notifications

| Who | Hears about |
|---|---|
| Reporters | Review, start of work, repair to check, reopening, rejection, merge, closing |
| Worker | A new task, or a task that was taken away |
| Department admins | New report, issue moved to them, disputed repair, overdue issue |
| Super admins | Twice the SLA; every reopening from the second on |

They are saved in the same transaction as the change. Nobody is told about their own action, and messages contain no names, descriptions or places. The app asks for the unread count every 30 seconds while its tab is visible.

## 10. Technical challenges

| Challenge | Approach |
|---|---|
| Two people report the same new pothole at once, and both checks find nothing | `pg_advisory_xact_lock` on the category and the map squares (550 m) within 500 m, always in the same order, then recheck inside the transaction. If a new candidate has appeared, return 409 with candidates and let the citizen choose. A client that has already seen those candidates sends their ids to continue. |
| Double tap or network retry | Unique `(reporter_id, idempotency_key)`; return the original result. |
| Two admins act on one issue | Each action sends the `version` it was based on. The server locks the row, compares, and the loser gets 409. Unique active-assignment index as a backstop. |
| Phone GPS is inaccurate | Store accuracy, let the user move the pin, and suggest duplicates instead of merging automatically. |
| Radius differs by problem | Per-category `duplicate_radius_m`: start near 20 m for potholes and 50 m for garbage, then tune. |
| Fake resolution photos | Require a new photo taken on site and warn the admin if it was added far from the issue: more than 100 m after allowing for the phone's stated accuracy. The browser's location is used, because phones and our own photo cleaning often remove it from the file. Only the distance is stored. A missing or refused location is fine, and nothing is rejected automatically. This discourages cheating but cannot prove work, since location can be faked. Citizen verification is the real check. |
| Unsafe uploads | Check file signature, cap size and pixel count, re-encode to JPEG (which drops metadata), use random names, and serve with `nosniff`. |
| Faces and number plates in photos | Photos stay private until an admin approves them. |
| Scheduled jobs run twice with two instances | Claim rows with `FOR UPDATE SKIP LOCKED`. A unique key lets only one run record an escalation, and only that run notifies. |
| Spam reports | Limit submissions per user, new accounts per IP, and logins per IP and account; show rejection rate to admins. |

The first version locked the whole category. The load test showed people in different parts of the city waiting for each other, so the lock now covers only the squares around the place. 500 m is the largest duplicate radius a category may have.

## 11. Milestones

Eight milestones, worked through in order. Each one ships a usable slice **with its UI**; leaving the frontend until the last milestone, as the spec did, hides design mistakes until late.

1. **Scaffold, Docker Compose, V1 migration, CI, authentication.** Done when: register and log in from the UI; CI is green.
2. **Report submission with a pin picker, images, My Reports.** Done when: a phone can submit a photo report, also when GPS is blocked.
3. **Issue map, nearby search, join, idempotency, locking.** Done when: the concurrent-submission test passes.
4. **Review, reject, merge, assign.** Done when: an admin can process a queue. **Built.**
5. **Worker flow, resolve, verification, reopening.** Done when: full lifecycle works end to end. **Built.**
6. **Priority, SLA, escalation, notifications.** Done when: an overdue issue escalates with no human action. **Built.**
7. **Dashboard, public map, load test.** Done when: Section 4 targets are measured and written down. **Built;** results in `PERFORMANCE.md`.
8. **Finish.** Remaining admin features, redesigned frontend, one million issues, browser tests, backup and restore, one command to start. Done when: a clean clone starts with `docker compose up`. **Built.**

## 12. MVP and later

**MVP:** everything in section 4.

**Later, each with a trigger:**

| Feature | Add when |
|---|---|
| Text similarity ranking (`pg_trgm`) | Nearby lists are too long to scan |
| Hotspot clustering (`ST_ClusterDBSCAN`) | There are a few hundred real issues |
| Email notifications and password reset | Someone operates it and has a mail server |
| Photo classification | There are enough labelled photos to beat asking the user |
| Redis, WebSockets | See section 6 |
| Predicting recurrence | There is at least a year of data |
| Municipal integration | An authority agrees; look at the Open311 standard first |

## 13. Open questions

Only somebody who operates CivicFix can answer these. They block nothing.

1. Is the 7-day verification window right for the place?
2. Should workers be allowed to decline an assignment?
