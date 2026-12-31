# CivicFix

Report a pothole, a broken street light or a water leak, and follow the repair. A repair only counts when the people who reported the problem confirm it.

![Start page with a map and live numbers](docs/images/landing.webp)

## Features

- Report a problem in four short steps, with photos and a place on the map. A draft survives a reload.
- See what was already reported nearby and join it instead of reporting it twice.
- Confirm a repair, or dispute it with a photo to reopen it. If too few people answer, it closes as "not verified".
- Public map with filters and area search. Names, exact places and unchecked photos stay private.
- Admins review, assign, merge and move issues in a queue sorted by priority, and see results on a dashboard.
- Workers get a task list for the phone, with directions.
- Overdue issues are escalated automatically.

| An issue, before and after | On a phone |
|---|---|
| ![Issue page with photos and a timeline](docs/images/issue.webp) | ![Home, reporting, checking a repair, and tasks](docs/images/phone.webp) |

The pictures show demo data.

## Tech stack

- **Backend:** Java 21, Spring Boot, Spring Security, JPA, Flyway
- **Database:** PostgreSQL with PostGIS
- **Frontend:** React, TypeScript, Vite, Tailwind CSS, Leaflet
- **Tests:** JUnit, Testcontainers, Vitest, Playwright

## Run it

You need [Docker](https://docs.docker.com/get-docker/). With demo data:

```sh
docker compose -f compose.yaml -f compose.demo.yaml up
```

Open http://localhost:8088. Sign in as `citizen`, `worker`, `admin` or `super`, each followed by `@civicfix.demo`. This shows the password:

```sh
docker compose -f compose.yaml -f compose.demo.yaml exec backend sh -c "cat /secrets/DEMO_PASSWORD"
```

For an empty app, run `docker compose up`. If port 8088 is taken, set `CIVICFIX_PORT` to another one.

## Work on the code

You need Docker, JDK 21 and Node 26. Copy `.env.example` to `.env` and fill in both secrets.

```sh
docker compose -f compose.dev.yaml up -d      # database
cd backend && ./mvnw spring-boot:run          # http://localhost:8081
cd frontend && npm ci && npm run dev          # http://localhost:5173, in a second terminal
```

Tests: `./mvnw verify` in `backend`; `npm test` and `npm run e2e` in `frontend`.

More: [design](docs/DESIGN.md), [load test](docs/PERFORMANCE.md).
