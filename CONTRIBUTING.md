# Contributing

Thank you for looking at CivicFix. It is a student project that people run on their own computer, so small and well explained changes work best.

## Before you start

1. Open an issue first if the change is larger than a small fix. That saves you work if it does not fit.
2. Read the section of [docs/DESIGN.md](docs/DESIGN.md) that your change touches. If the design is wrong, change it in the same pull request.

## Set up

You need Docker, JDK 21 and Node 26. The commands are under "Work on the code" in the [README](README.md#work-on-the-code).

## Rules that must hold

- Status, priority and assignment belong to the issue, never to a report.
- A status changes only through `IssueLifecycleService`, which also writes the history.
- Duplicates are suggested, never merged by the program. Reports are never deleted.
- The service layer checks the department and the owner, not only the role.
- Public answers never contain who reported something, where exactly a reporter stood, or a photo that no admin approved.
- An issue closed without enough answers is never counted as verified.

## Pull requests

- One concern each, with a subject such as "Add a filter for severity".
- Add or change tests. Every protected endpoint has a test for the wrong role and for the wrong department or owner.
- Change the database only with a new file in `backend/src/main/resources/db/migration`. Never edit one that exists.
- Run what CI runs: `mvnw verify` in `backend`, then `npm run lint`, `npm test` and `npm run build` in `frontend`. For a change to the main journey also `npm run e2e`.
- For a change that people see, look at it at 360 px and 1280 px wide, in light and dark, and add a screenshot.
- Never commit `.env`, a password, a real address or a photo of a real person.
