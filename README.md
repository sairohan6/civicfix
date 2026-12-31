# CivicFix

[![CI](https://github.com/sairohan6/civicfix/actions/workflows/ci.yml/badge.svg)](https://github.com/sairohan6/civicfix/actions/workflows/ci.yml)

Report a pothole, a broken street light or a water leak. The team must show a photo of the repair, and **the people who reported it decide whether it is really fixed**.

![The start page: "It's fixed when you say it's fixed", with a map and live numbers](docs/images/landing.webp)

All pictures here show invented demo data. CivicFix is a student project that runs on your own computer. It is not a service of any city.

## The problem

Most complaint systems let the department that does the work also close the complaint. "Resolved" then means that someone pressed a button. The person at the pothole has no say, and the statistics look better than the street.

## What makes CivicFix different

- **A repair is only a claim** until more than half of the people who reported it confirm it.
- **One dispute with a photo reopens it**, with a new deadline. After the second failed repair, the super admin is told.
- **Silence is not success.** If too few people answer within 7 days, the issue closes as "Closed, not verified". It is counted apart, and never as a success.
- **Duplicates are suggested, not merged.** The app shows what was already reported nearby, and a person decides.
- **Priority explains itself.** Every score shows what it is made of: severity, safety, people and waiting time.
- **Reporters stay private.** The public never sees names, descriptions, exact places or photos that no admin approved.

| Before, after, and what happened | A phone-first app for citizens and workers |
|---|---|
| ![An issue page with before and after photos and a timeline](docs/images/issue.webp) | ![Four phone screens: home, reporting, checking a repair, a worker's tasks in dark mode](docs/images/phone.webp) |

| Admins: queue with details beside it | Dashboard, in dark mode |
|---|---|
| ![The admin queue with an open issue in a side panel](docs/images/queue.webp) | ![The dashboard with the verified resolution rate](docs/images/dashboard-dark.webp) |

| Public map | Dashboard, in light mode |
|---|---|
| ![The public map with grouped markers and a list](docs/images/map.webp) | ![The same dashboard in light mode](docs/images/dashboard.webp) |

## Quick start

You only need [Docker](https://docs.docker.com/get-docker/).

```sh
git clone https://github.com/sairohan6/civicfix.git
cd civicfix
docker compose -f compose.yaml -f compose.demo.yaml up
```

The first start downloads and builds everything, which takes a few minutes. Then open **http://localhost:8088**. If that port is taken, set the variable `CIVICFIX_PORT` to another one first.

This starts CivicFix with about 90 invented issues in Hyderabad. The password for the demo accounts was made on the first start. Show it with:

```sh
docker compose -f compose.yaml -f compose.demo.yaml exec backend sh -c "cat /secrets/DEMO_PASSWORD"
```

| Sign in as | To see |
|---|---|
| `citizen@civicfix.demo` | Reporting, my reports, judging a repair |
| `worker@civicfix.demo` | Tasks, directions, finishing with a photo |
| `admin@civicfix.demo` | The queue of one department |
| `super@civicfix.demo` | All departments, people, setup |

**Without demo data:** `docker compose up`. It has its own, empty database. Register in the app, then start once more with the variable `FIRST_ADMIN_EMAIL` set to your email to become the first super admin.

**Stop:** Ctrl+C. The data stays. Adding `down --volumes` to the same `docker compose` command deletes it.

### A tour in five minutes

1. Open the start page and the map without signing in.
2. As the **citizen**, report a pothole. Reload the page halfway: the draft is still there.
3. As the **admin**, open it in the queue, accept it with a severity and assign it to Demo Worker.
4. As the **worker**, start the task, add a photo and mark it as repaired.
5. As the **citizen**, press "No, it is not", add a photo, and see it open again.
6. Repair it once more, confirm it, and look at the timeline and the dashboard.

## How it is built

```mermaid
flowchart LR
  B[Browser<br/>React, TypeScript, Leaflet] -->|port 8088| N[nginx<br/>app files, security headers]
  N -->|/api| S
  subgraph S[Spring Boot, one application]
    direction TB
    R[report] --> I[issue<br/>lifecycle, priority, escalation]
    W[workforce] --> I
    V[verification] --> I
    I -.->|events| T[notification]
    A[analytics]
    M[media]
  end
  S --> D[(PostgreSQL<br/>with PostGIS)]
  S --> F[(Photo files)]
  B -.->|map pictures, area search| O[OpenStreetMap]
```

Java 21, Spring Boot 4.1, Spring Security, JPA, Flyway, PostgreSQL 18 with PostGIS, React 19, TypeScript, Vite, Tailwind CSS. [docs/DESIGN.md](docs/DESIGN.md) has the schema, the API, every status rule and the reasons.

## Engineering decisions worth a look

- **Two people report the same new pothole at once.** Both searches find nothing. A PostgreSQL advisory lock on the map squares around the place lets one through at a time, and the second search then finds the first issue. [`DuplicateGuard`](backend/src/main/java/com/civicfix/report/domain/DuplicateGuard.java)
- **One place changes a status.** It checks the transition and writes the history in the same transaction. [`IssueLifecycleService`](backend/src/main/java/com/civicfix/issue/domain/IssueLifecycleService.java)
- **Several servers can share the work.** Locks, limits and unique keys are all in PostgreSQL. A [script](loadtest/two-servers.mjs) starts two servers and lets them compete.
- **Sessions end at once** when an account is disabled or its password changes, although the access tokens are JWTs.
- **Photos are drawn again** on the server, so GPS data and anything hidden in the file is gone.
- **Numbers that need every issue are remembered** for at most a minute, and only when they are slow to work out. No Redis: the measurements did not call for it. [`Remembered`](backend/src/main/java/com/civicfix/common/memory/Remembered.java)

## Tests and measurements

| What | Result |
|---|---|
| Backend tests, against a real PostGIS | 390 |
| Frontend tests | 136 |
| Browser tests: the whole journey from report to confirmation, setup by a super admin, and pages per role | 3, also in CI |
| Lighthouse accessibility, 10 screens, phone and laptop | 100 on all |
| Lighthouse performance, same screens | laptop 98 to 100; phone 91 to 100, and 86 for the map |

**Load test with 1,000,000 issues.** 95 of 100 requests were answered within these times:

| People at once, browsing and reporting without a pause | Before | After | Target |
|---|---|---|---|
| 10 | 1,286 ms | **193 ms** | 300 ms |
| 50 | 2,344 ms | 1,075 ms | missed |
| 100 | 4,169 ms | 1,570 ms | missed |

The limits: the test, the server and the database shared one laptop, with made-up data and no real network. It handles about 200 requests a second. Beyond that its processor is full, and requests that carry a photo suffer first. [docs/PERFORMANCE.md](docs/PERFORMANCE.md) shows what was slow, what fixed it, and how to repeat it.

## Work on the code

You need Docker, JDK 21 and Node 26. Copy `.env.example` to `.env` and fill in both secrets.

```sh
docker compose -f compose.dev.yaml up -d      # only the database, on port 5432
cd backend && ./mvnw spring-boot:run          # port 8081. In PowerShell: .\mvnw spring-boot:run
cd frontend && npm ci && npm run dev          # http://localhost:5173, in a second terminal
```

The API documentation is at http://localhost:8081/swagger-ui.html, in development only.

```sh
cd backend && ./mvnw verify                           # needs Docker
cd frontend && npm run lint && npm test && npm run build
cd frontend && npm run e2e                            # starts its own copy in Docker and removes it
```

### Backup and restore

For the app from the quick start without demo data:

```sh
docker compose run --rm backup                                    # writes backups/<date>
docker compose stop backend
docker compose run --rm restore /backups/<date>
docker compose up
```

A restore checks the files first, and keeps the database from before under another name. For the development database, add `-f compose.dev.yaml` after `docker compose`. In Git Bash on Windows, put `MSYS_NO_PATHCONV=1` before the restore command.

## Project structure

```
backend/      Spring Boot, one package per feature
frontend/     React, one folder per feature; e2e/ has the browser tests
docs/         design, performance, pictures
loadtest/     one million issues, load generator, two-server check, raw results
scripts/      secrets on the first start, backup, restore
compose.yaml  the whole app; compose.demo.yaml adds demo data; compose.dev.yaml is only the database
```

## What is not built

- **It is not online and has no users.** It was never tried by a real city.
- No emails, so no password reset and no check that an address is real.
- No recognition of what a photo shows, no text similarity, no predictions.
- A photo and a location can be faked. The confirmation by the reporters is the real check.
- To run several servers on different machines, the photos need shared storage.
- English only.

Built with [Claude Code](https://claude.com/claude-code), which wrote the code under my direction.

[MIT licence](LICENSE) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)
