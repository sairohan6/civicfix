# Final milestone checklist (temporary; deleted at the end)

Rules: never touch the real data (container `civ-db-1`, port 5432, `backend/uploads`). Stop the dev backend before compiling.

## 1. Audit: found and to fix
- [x] Transfer to another department, department and category editing: in the design, not built
- [x] Disabled users: column exists, nobody can set it, and an access token would work for 15 more minutes
- [x] `available` flag of workers: nobody can change it. Remove it
- [x] Login limiter is in memory: wrong with two servers, and parallel guesses slip past it
- [x] Rejection rate for admins (section 10): missing
- [x] `ImageKind.BEFORE` is never used
- [x] No CSP or other headers for the web app itself
- [x] No 404 or no-permission page: unknown addresses silently go home
- [x] DESIGN.md: pilot, hosting and nightly backup no longer match

## 2. Features
- [x] Departments, categories, enable or disable users
- [x] Transfer with a reason
- [x] Change name and password, other sessions end
- [x] Demo data

## 3. Frontend
- [x] Tokens with dark mode, layout, landing page
- [x] Report steps with draft
- [x] Issue page for reporters and visitors
- [x] Map: clusters, filters, area search, list beside it
- [x] Admin workspace, dashboard charts, setup pages
- [x] Worker tasks
- [x] 404, no permission, account
- [x] Screenshots reviewed, Lighthouse

## 4. One million issues
- [ ] Baseline, 10/50/100 users, mixed writes
- [ ] Fixes one at a time
- [ ] Two backends together
- [ ] PERFORMANCE.md

## 5. Quality and security
- [ ] Browser tests in CI
- [ ] API docs in development only
- [ ] Security review, dependencies, Git history
- [ ] Backup and restore, tested
- [ ] Dead code and packages

## 6. docker compose up from a clean clone
- [ ] Done and proven

## 7. GitHub
- [ ] README, licence, contributing, security, templates, Dependabot
- [ ] LEARN.md finished and untracked, CLAUDE.md without personal notes
- [ ] Text and clicks for the repository (gh is not installed)

## 8. Finish
- [ ] All tests, full journey in the browser, report
