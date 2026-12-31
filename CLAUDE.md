# CivicFix

Civic issue reporting where a fix counts only after the people who reported it can confirm or dispute it. `docs/DESIGN.md` is the source of truth for scope, schema, API and lifecycle. Read the relevant section before starting a task.

## Working with me

- I am a final-year IT student building this for my resume and must be able to defend every part in an interview.
- Work through the milestones in DESIGN.md section 11 in order, in small steps. When a milestone's checks and tests pass, summarise it briefly and continue to the next one.
- You write all the code, including the core logic: duplicate locking, lifecycle rules and priority scoring. Do not pause for me to write code, and do not ask me interview questions.
- Stop only if something fails or you need a decision from me.
- Before each step, give a short plan: files, endpoints, and the main decision with one alternative.
- In each milestone summary, show in simple steps how to run it and what I should see.
- Keep `docs/LEARN.md` up to date. I am new to these topics. For each core part explain in simple words: the problem, how our code solves it, a small example, which file to read, and 3 interview questions with answers. Update it in the same step as the code.
- If a request conflicts with DESIGN.md, say so. If the design is wrong, propose a change to it.
- Never present a stub as finished. Mark unfinished work clearly.

## Stack

- Backend: Java 21, Spring Boot 4.1.x, Maven, Spring Security, Spring Data JPA, Flyway
- Database: PostgreSQL with PostGIS
- Frontend: React, TypeScript, Vite, Tailwind CSS, React Router, Axios, Leaflet, lucide-react for icons
- Tests: JUnit 5, Testcontainers, Vitest

Not in the MVP: Redis, WebSockets, Python services, microservices, LLM features. Do not add them or other new infrastructure without asking.

Check current documentation for Spring Boot 4; many online examples target version 3.

## Layout

```
backend/     Spring Boot application
frontend/    React application
docs/        DESIGN.md, LEARN.md, PERFORMANCE.md
loadtest/    seed.sql, run.mjs and their results
compose.yaml PostgreSQL with PostGIS
```

## Rules that must hold

1. Status, priority and assignment belong to `civic_issue`, never to `report`.
2. Status changes only through the issue lifecycle service, which checks the transition and writes `status_history` in the same transaction.
3. Never merge duplicates automatically. Suggest; a person decides. Never delete a report.
4. Check department and ownership in the service layer, not just the role.
5. Public endpoints never return reporter identity, report-level locations or unapproved photos.
6. `UNVERIFIED` closures are never counted as verified.

## Conventions

- Package by feature, then `api`, `domain`, `data`. Modules call each other's services, not repositories.
- Controllers handle HTTP only. Never return entities; use record DTOs with bean validation.
- Errors use `ProblemDetail` from one global handler.
- Schema changes only through new Flyway migrations. Never edit an applied one. Set `ddl-auto=validate`.
- Inject `Clock`; do not call `Instant.now()` directly in business logic.
- PostGIS points are longitude first, then latitude.
- Secrets come from environment variables. Commit `.env.example`, never `.env`.
- Do not log passwords, tokens or exact citizen locations.

## Visual design

A trustworthy, modern civic app: clean and friendly, not an admin template. Its look comes from road signs: sign blue, sign lettering and one dashed road line. Applies to every screen.

- Colours, text sizes and shadows come only from the tokens in `frontend/src/index.css`. Tailwind's default palette and sizes are switched off; add a token there rather than a one-off value.
- Every colour token has a light and a dark value. `tokens.test.ts` checks the contrast of both: 4.5:1 for text, 3:1 for input borders. The person's choice is on the account page; the default follows the device.
- One strong colour, `primary` (road-sign blue), on neutral backgrounds. It marks the main action, links and the current page. `deep` is for the one large blue area a page may have.
- Each issue status has one fixed colour and icon, shown only through `StatusBadge` and always with its text label. "Closed, verified" and "Closed, not verified" must never look alike.
- Fonts, bundled with the app: Overpass (`font-sign`) for headings and large numbers, Public Sans for everything else. Use `text-display`, `text-title`, `text-heading`, `text-body` and `text-caption`; nothing smaller.
- Icons only from lucide-react: 20 px beside text, always with a label or `aria-label`. A category gets its icon from `categoryIcon.ts`.
- Build screens from `src/components`: Page, PageHeader, Button, Input, Card, StatusBadge, Timeline, EmptyState, LoadFailure, Skeleton, Pager and toast. Extend these before making a new one.
- Signed-in pages sit inside `AppLayout`: bottom navigation on phones, sidebar from 1024 px. "Report a problem" stays one tap away in both. Pages for everyone sit in `PublicLayout`.
- Every list has a loading, empty, error and filled state. An empty state says what will appear and what to do next. A page someone may not open says so and never redirects silently.
- Everything works with the keyboard alone. Keep the visible focus ring and make tap targets at least 44 px high.
- Movement only where it explains a change (a panel opening, a toast arriving), never for `prefers-reduced-motion`.
- Charts: one measure per chart, thin bars, text in ink colours, and the same numbers as a table.
- No decorative animation, fake data or controls that do nothing.
- Check each new screen at 360 px and 1280 px wide, in light and dark, before calling it done. Aim for 90 or more in Lighthouse.

## Tests

- Unit test every allowed and forbidden lifecycle transition, and the priority formula.
- Integration tests run against real PostGIS through Testcontainers, not H2.
- Concurrency tests are required for simultaneous submission, double assignment and repeated idempotency keys.
- Every protected endpoint has a test for the wrong role and for the wrong department or owner.
- Run the tests before saying a step is done, and report failures honestly.

## Commands

Keep current as the project grows. Ports: backend 8081, frontend 5173, phone testing 5174, database 5432. The backend needs JDK 21, and the build fails on any other version. In PowerShell, set it for the current window first:

`$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"`

- First time only: copy `.env.example` to `.env` and fill in both secrets; `cd frontend; npm ci`
- Database: `docker compose up -d`
- Backend: `cd backend; .\mvnw spring-boot:run`
- Backend tests: `cd backend; .\mvnw verify` (Docker must be running)
- Frontend: `cd frontend; npm run dev`, then open http://localhost:5173
- On a phone (same Wi-Fi): `cd frontend; npm run phone`, then open the `https://<Wi-Fi address>:5174` it prints and accept the certificate warning. Development only; it serves a build, so run it again after changes. Never weaken the cookie settings instead.
- Frontend checks: `cd frontend; npm run lint; npm test; npm run build`
- Load test: see "Repeat it" in `docs/PERFORMANCE.md`. It uses its own database on port 5433 and backend on 8082. Never point it at the real database.

## Git

Small commits, one concern each, with an imperative subject. Commit only when I ask.
