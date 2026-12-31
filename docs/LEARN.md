# Learn CivicFix

Simple explanations of the core parts, for study and interviews. Each part has the problem, how the code solves it, a small example, the file to read, and three questions with answers.

Words used often:

- **Transaction:** a group of database changes that all happen, or none do. **Commit** means "keep them". **Rollback** means "undo them".
- **Race condition:** a bug that appears only when two things happen at almost the same time.
- **Lock:** a "wait your turn" sign. One holder at a time; the others wait.

## 1. Staying signed in safely

**Problem.** The server must know who is calling, on every request. If a stolen login works for weeks, that is dangerous. If you must type your password every 15 minutes, nobody will use the app.

**Our solution.** Two tokens. The **access token** (a JWT) is sent with each request and lasts 15 minutes. The **refresh token** sits in a cookie that JavaScript cannot read, and is used only to get a new access token. Each refresh token works once. If an old one is used again, two people must have it, so every session of that user ends.

**Example.** You sign in and get refresh token A. After 15 minutes the app swaps A for B. A thief who copied A tries it later. The server sees that A was already used, and ends all your sessions. You sign in again; the thief has nothing.

**One exception.** If you reload the page while the swap is under way, B never reaches you, and you honestly send A again. So A keeps working for 30 seconds. A browser test found this: before, such a reload signed people out on all their devices.

**Read.** `backend/src/main/java/com/civicfix/identity/domain/AuthService.java`, method `refresh`.

**Interview questions**

1. *Why store only a hash of the refresh token?* If someone reads the database, a hash cannot be used to sign in. The real token exists only in the user's cookie.
2. *Why does `refresh` use `noRollbackFor`?* On reuse we revoke all sessions and then throw an exception. Normally an exception undoes the transaction, which would undo the revoking too. `noRollbackFor` keeps it.
3. *Why keep the access token in memory and not in `localStorage`?* A script injected into the page can read `localStorage`. Memory is harder to reach, and the token is lost on reload, when the cookie gets a new one.

## 2. Cleaning uploaded photos

**Problem.** A phone photo can hide the GPS position of someone's home. A file named `photo.jpg` might not be a photo. A tiny file can also claim to be a huge picture and use up the server's memory.

**Our solution.** The server never keeps the uploaded file. It checks the first bytes to see the real type, checks the size of the picture before opening it, turns it upright, and draws the pixels into a new JPEG. Only pixels are copied, so hidden data is left behind.

**Example.** You upload a sideways photo with GPS data inside. We save a new upright JPEG with a random name and no GPS data.

**Read.** `backend/src/main/java/com/civicfix/media/domain/PhotoProcessor.java`.

**Interview questions**

1. *Why not trust the file name or content type?* The sender chooses both, so they can lie. The first bytes of the file show what it is.
2. *Why process photos before the transaction starts?* It is slow. Doing it inside would hold a database connection, and there are only a few of them.
3. *What if the photo is saved but the transaction fails?* The file is left without a database row. A daily job deletes such files once they are a day old.

## 3. Finding problems nearby

**Problem.** Before you report a pothole, we want to show potholes already reported within 20 metres. Latitude and longitude are angles, not metres, and checking every issue one by one is slow.

**Our solution.** PostGIS adds places to PostgreSQL. `ST_DWithin` asks "is this within N metres?", and a special index (GiST) lets it skip places that are far away. Each category has its own distance.

**Example.** A pothole 15 m from your pin is suggested, because the pothole limit is 20 m. One 25 m away is not. For garbage the limit is 50 m.

People also file one problem under different categories: is it a "blocked drain" or a "water leak"? So we show issues of other categories within 15 m too, in a separate box that never stops you from sending.

**Read.** `backend/src/main/java/com/civicfix/issue/data/CivicIssueRepository.java`, method `findOpenNear`.

**Interview questions**

1. *Why does PostGIS take longitude first?* It uses x then y, and longitude is x. Swapping them puts the point in the wrong place, so one small class, `Places`, does it for everyone.
2. *What is the difference between `geography` and `geometry`?* `geography` measures on the round Earth and answers in metres. `geometry` is a flat plane. We use `geography` for distance, and `geometry` for the rectangle of the public map.
3. *Why check the distance again when someone joins an issue?* The app can be bypassed. Reporters vote on whether a fix is real, so joining from far away would let people cheat.

## 4. Two people report the same new problem at once

**Problem.** Asha and Ravi stand at the same new pothole and press Send together. The server looks for nearby issues for each of them. Both searches find nothing, because neither report is saved yet. Now there are two issues for one pothole.

**Our solution.** Before opening an issue, take a lock in PostgreSQL for that category **around that place**. The map is cut into squares of about 550 m. A report locks every square within 500 m of it, so two people near each other always want at least one square in common. Only one of them gets through at a time. The other waits until the first transaction has finished, and **then** searches. Now the search finds the first issue, and we ask: "Is it the same one?" We never decide that ourselves.

**Example.**

1. Asha gets the lock. Ravi waits.
2. Asha's search finds nothing. Her issue is saved, and the commit releases the lock.
3. Ravi's turn. His search finds Asha's issue, so he gets a 409 answer with that issue in it.
4. Ravi says "same problem" and joins it, or says "different" and sends again.

**Read.** `backend/src/main/java/com/civicfix/report/domain/DuplicateGuard.java`, then its test `DuplicateGuardTest.java`.

**Interview questions**

1. *Why not use Java's `synchronized`?* It ends when the method returns, which is before the commit, so the next person still would not see the new issue. It also works in only one copy of the application.
2. *Why search after taking the lock and not before?* A search made before waiting is out of date by the time the wait ends. It would miss the issue we were waiting for.
3. *Why not lock the whole category? It is simpler.* We did at first. The load test showed that people in different parts of the city waited for each other, so we lock small squares now. Several locks bring a new danger, a deadlock, so everyone takes them in the same order: smallest number first.

## 5. Pressing Send twice

**Problem.** Your phone sends a report, but the answer is lost because the signal drops. You press Send again. Without care, that is two reports.

**Our solution.** The form makes one random **idempotency key** when it opens and sends it every time. The database allows each key once per person. If the key is already there, the server returns the first result.

**Example.** The first try saves report 12, but the answer is lost. The second try has the same key, so the server answers "report 12" and saves nothing new.

**Read.** `backend/src/main/java/com/civicfix/report/domain/ReportService.java`, method `submit`.

**Interview questions**

1. *What does "idempotent" mean?* Doing it many times has the same effect as doing it once.
2. *Why is a check before saving not enough?* Two copies can both check before either is saved. The unique rule in the database is what decides; the check only makes the usual case quick.
3. *Why make the key when the form opens, not when Send is pressed?* A new key on each press would make every retry look like a new report.

## 6. Which status may follow which

**Problem.** An issue moves through steps: reported, under review, assigned and so on. If any code could set any status, a rejected issue could suddenly be "assigned", and nobody would know who did it.

**Our solution.** One small table lists each action, the statuses it may start from, and the status it leads to. Everything else is forbidden. Only one class, the lifecycle service, may change a status, and it writes a history row in the same transaction.

**Example.** "Reject" is allowed only from "Under review". If an admin tries to reject an issue that is already assigned, the server answers 409 and nothing changes.

**Read.** `backend/src/main/java/com/civicfix/issue/domain/IssueAction.java`, then `IssueLifecycleService.java`. The test `IssueActionTest.java` tries every action in every status.

**Interview questions**

1. *What is this pattern called?* A state machine: a fixed set of states, and a list of allowed moves between them.
2. *Why write history in the same transaction?* Otherwise a crash in between could leave a new status with no record of it, or a record of something that never happened.
3. *Why does the server send the list of allowed actions to the screen?* So the rules live in one place. The screen shows only useful buttons, and the server still checks every request, because the screen can be bypassed.

## 7. Two admins act on the same issue

**Problem.** Two admins open the same issue. One gives it to Ravi, the other to Meena, a second later. The second would silently undo the first.

**Our solution.** Every issue has a **version** number that goes up with each change. The screen sends back the version it showed. The server locks the row, compares the numbers, and refuses if they differ.

**Example.** Both admins see version 3. The first assigns Ravi, and the version goes up. The second sends "version 3", gets a 409, and the page loads again and shows that Ravi has the task.

**Read.** `IssueLifecycleService.java`, method `begin`. Then the test `twoAdminsAssigningAtOnceGiveOneTask` in `ReviewApiTest.java`.

**Interview questions**

1. *What is optimistic locking?* You do not stop others from reading or editing. You check at the end whether something changed, and refuse if it did. It suits cases where clashes are rare.
2. *Then why also lock the row?* The lock is held only for a moment, during the save. It makes the second admin wait and see the new version, and it stops a citizen from joining an issue while it is being merged away.
3. *How can locking two issues in a merge go wrong?* If one merge locks A then B and another locks B then A, each waits for the other forever: a **deadlock**. We always lock the smaller id first, so that cannot happen.

## 8. Merging duplicates

**Problem.** Two issues turn out to be one problem. Deleting one would lose what people reported.

**Our solution.** An admin picks the issue to keep. In one transaction the other issue closes as "Merged", its reports and photos move over, and its worker's task ends. Nothing is deleted.

**Example.** Issue 18 (pothole) and issue 19 (water leak) are the same broken pipe. The admin merges 19 into 18. The person who reported 19 now sees the progress of 18.

**Read.** `backend/src/main/java/com/civicfix/review/domain/ReviewService.java`, method `merge`.

**Interview questions**

1. *Why must it be one transaction?* If the server stopped halfway, an issue could be closed while its reports were still in it. With a transaction, all of it happens or none of it does.
2. *Why is merging never automatic?* Two real problems can be close together. A wrong merge hides one of them, so a person decides.
3. *Why does this live in its own `review` package?* It needs issues, reports, photos and tasks. Putting it above them keeps those modules from depending on each other in a circle.

## 9. Who may do what, and the first admin

**Problem.** A role in the login token can be up to 15 minutes old. An admin of Roads must not touch Water's issues. And someone has to be the first admin, before any admin exists.

**Our solution.** For each admin request, the server reads the person's role and department from the database and compares the department with the issue's. The first admin registers normally. Then whoever runs the server writes that email in a setting and restarts. It works only while there is no super admin.

**Example.** You remove someone's admin role. Their token still says "admin", but their next request is refused, because the database says "citizen".

**Read.** `backend/src/main/java/com/civicfix/identity/domain/UserService.java` and `FirstAdmin.java`.

**Interview questions**

1. *What is the difference between authentication and authorisation?* Authentication asks "who are you?". Authorisation asks "may you do this?".
2. *Why is hiding a button not security?* Anyone can send a request without our screens. Hiding is for comfort; the server's check is the protection.
3. *Why no default admin password?* Default passwords get forgotten, and attackers try them first. Here there is nothing to leak: the setting holds only an email.

## 10. Closing has to be earned: the vote

**Problem.** In many complaint apps the office marks a problem as "resolved" and nobody checks. We want the people who reported it to decide.

**Our solution.** The worker must add a photo of the finished work. Then each reporter can answer once:

- More than half say "fixed": closed as **verified**.
- One person says "not fixed", with a photo: the issue opens again at once.
- Neither happens within 7 days: closed as **not verified**, which is never counted as a success.

Every repair is a new **round**, so answers about the first repair never count for the second.

**Example.** Three people reported a pothole. Asha confirms: 1 of 3, so nothing happens yet. Ravi confirms: 2 of 3 is more than half, so it closes as verified. If Ravi had sent a photo of the hole instead, the issue would have gone back to the admin.

**Read.** `backend/src/main/java/com/civicfix/verification/domain/VerificationService.java` and `VoteCount.java`.

**Interview questions**

1. *Why does closing need a majority, but reopening only one person?* A wrong closing hides a real problem, and a wrong reopening only costs one more check. So the careful choice is to make reopening easy. The photo keeps it honest.
2. *Why are staff not counted?* A worker could report a problem and then approve their own work. They cannot vote, so counting them in the total would make a majority harder or impossible to reach.
3. *Why does the browser send the round number?* Someone may have an old page open. Without the number, their answer about the first repair could be saved for the second one.

## 11. Two people vote at the same moment

**Problem.** Three people reported an issue, so two confirmations close it. Asha and Ravi press "fixed" together. Each vote is counted before the other is saved, so both see "1 of 3". Both votes are stored, and yet the issue stays open. This is called a **lost update**.

**Our solution.** Before counting, lock the issue's row. The second vote waits until the first is saved, and then counts both.

**Example.**

1. Asha's vote locks the row. Ravi's vote waits.
2. Asha's vote is saved: 1 of 3. The lock is released.
3. Ravi's vote is saved and counted: 2 of 3. The issue closes.

**Read.** `VerificationService.java`, method `record`, and the test `twoConfirmationsAtOnceAreBothCounted` in `VerificationTest.java`. Without the lock, that test fails.

**Interview questions**

1. *Why does the unique rule in the database not solve this?* It stops one person from voting twice. Here two different people vote once each, so no rule is broken. The mistake is in the counting.
2. *What if a deciding "fixed" and a "not fixed" arrive together?* The lock puts them in order. The first one changes the status, and the second is told that the issue is no longer waiting.
3. *Does the lock make the app slow?* No. Only votes on the same issue wait for each other, and only for a few milliseconds.

## 12. A job that closes issues after 7 days

**Problem.** Nobody presses a button when 7 days are over. And if two copies of the server run, both may try to close the same issue.

**Our solution.** Every 10 minutes a scheduled job looks for repairs that are older than 7 days. It locks the rows it takes and **skips** rows that someone else holds (`FOR UPDATE SKIP LOCKED`). A closed issue no longer matches the search, so running the job twice does no harm.

**Example.** Servers A and B start the job together. A locks issue 5. B skips it. A closes it. In the next run, neither finds issue 5.

**Read.** `VerificationService.java`, method `closeUnanswered`, and `lockResolvedBefore` in `CivicIssueRepository.java`.

**Interview questions**

1. *How do you test 7 days without waiting?* The code never asks the computer for the time directly. It asks a `Clock` object. The test passes in its own clock and moves it forward.
2. *What does `SKIP LOCKED` do?* It leaves out rows that are locked by someone else, instead of waiting for them. That fits jobs where another worker is already handling the row.
3. *Why store why it was closed, and not just "closed"?* "Verified" and "nobody answered" are very different results. Mixing them would make the success rate look better than it is.

## 13. Who may see a photo

**Problem.** Photos can show faces or homes. An admin, the worker, the reporters and the public must each see different ones.

**Our solution.** Every photo starts private. The public address returns a photo only if an admin approved it **and** its issue is on the public map. For signed-in people, small rules each answer "may this person see it?", and one yes is enough.

**Example.** The after-photo of issue 5: its reporters can see it, because they judge the repair. A visitor gets "not found" until the admin approves it.

**Read.** `backend/src/main/java/com/civicfix/media/domain/ImageService.java` (`load` and `loadPublic`) and `PhotoAccess.java`.

**Interview questions**

1. *Why answer "not found" instead of "not allowed"?* "Not allowed" would confirm that the photo exists. "Not found" tells a stranger nothing.
2. *Why is `PhotoAccess` an interface?* Reports and tasks know who their people are, but they already use the photo module. If the photo module also used them, there would be a circle. With an interface, they plug their rules in from outside.
3. *Why does the server not let browsers store approved photos?* If an admin takes an approval back, the photo should disappear at once, and not live on in a cache.

## 14. A priority score that explains itself

**Problem.** An admin has 50 open issues. Which one comes first? "Oldest first" would put an old, harmless issue before a dangerous new one. And if the app only shows a number, nobody trusts it.

**Our solution.** Every open issue gets 0 to 100 points from four parts. We store each part with the total, so the admin sees the reason.

| Part | Most points | When it is full |
|---|---|---|
| Severity (set by the admin) | 35 | Level 4 |
| Safety risk of the category | 25 | The most dangerous category |
| Different people who reported it | 20 | 20 people |
| Waiting time | 20 | The deadline is reached |

**Example.** A pothole with severity 3, safety 0.8, 5 reporters, halfway to its deadline: 23.3 + 20.0 + 10.7 + 10.0 = 64.1. (The exact values add up to 64.08; the rounded ones look like 64.0.)

**Read.** `backend/src/main/java/com/civicfix/issue/domain/PriorityScore.java` for the formula, `PriorityService.java` for when it runs, and `PriorityScoreTest.java`.

**Interview questions**

1. *Why a logarithm for the number of reporters?* The second reporter tells us a lot, and the tenth very little. With a logarithm each new person adds less, so a group of friends cannot push their issue to the top.
2. *When is the score calculated?* After every change, as the last step of the same transaction, and every hour, because waiting time grows without anyone touching the issue.
3. *Why does a new score not change the issue's version?* The version tells an admin that their screen is outdated. If the hourly job changed it, the admin's work would be refused every hour for no reason.

## 15. Telling someone when an issue is stuck, exactly once

**Problem.** Nobody notices an issue that is simply forgotten. So a job looks every minute for issues past their deadline. But if two copies of the server run the job at the same moment, the admin could get every alert twice.

**Our solution.** Two protections:

1. **Skip locked rows.** Each job locks the issues it takes, and skips those that the other job holds.
2. **A unique key.** The table `escalation` allows one row for each issue, deadline, level and reason. We insert with `ON CONFLICT DO NOTHING`, which reports how many rows were added: 1 or 0. Only the job that gets 1 sends the alert.

**Example.** Jobs A and B both find issue 7 overdue. A inserts the row and gets 1, so it tells the admin. B tries the same insert and gets 0, so it stays quiet.

**Read.** `EscalationService.java`, `lockOverdue` in `CivicIssueRepository.java`, `insertIfNew` in `EscalationRepository.java`, and the test `twoJobsAtOnceNeverTellAnyoneTwice`. All are in the `issue` package.

**Interview questions**

1. *Is `SKIP LOCKED` not enough alone?* No. B may have searched just before A finished and take the row just after A released it. B still believes the issue is new. The unique key catches that case.
2. *Why not first check whether the row exists, and then insert it?* Between the check and the insert, the other job can insert it too. One statement leaves no gap.
3. *An issue is reopened and becomes overdue again. Is that a duplicate?* No. It has a new deadline, so its round number is different, and the admin is told again.

## 16. Notifications without tying everything together

**Problem.** When a repair is disputed, reporters and admins must hear about it. If the code that changes a status also wrote messages, it would have to know about reports, users and tasks, and each new message would change it again.

**Our solution.** The issue module only **announces** what happened: "issue 5 moved to RESOLVED". This is an **event**. The notification module listens and decides who gets which message. It runs inside the same transaction, so the change and its messages are saved together or not at all.

The browser asks "how many unread?" every 30 seconds. This is called **polling**. A hidden tab does not ask.

**Example.** A worker finishes issue 5, and `IssueMoved` is sent. The listener finds its three reporters and saves three messages. Within 30 seconds their bells show 1.

**Read.** `backend/src/main/java/com/civicfix/notification/domain/IssueNotifier.java` and `frontend/src/features/notifications/useUnread.ts`.

**Interview questions**

1. *Why polling and not WebSockets?* Statuses change over hours, so 30 seconds is fast enough. Polling is a normal request, and there is no open connection to manage.
2. *What happens if saving a message fails?* The whole change is undone. That is right for rows in our own database. For email it would be wrong: a broken mail server must not stop the work, so emails would go into a queue.
3. *How do you keep someone from reading other people's notifications?* Every query includes the user id from the login token. Another person's notification gives "not found".

## 17. Was the repair photo taken at the place?

**Problem.** A worker could send a photo from the office. But a phone's location is often wrong, and a worker may refuse to share it.

**Our solution.** When the worker adds a photo, the browser asks for the location. The server measures the distance to the issue and keeps only that number. If it is clearly too far, the admin sees a warning. Nothing is ever refused.

**Example.** 150 m away with an accuracy of 10 m: at least 140 m, so there is a warning. 150 m away with an accuracy of 60 m: it could be 90 m, so there is none.

**Read.** `backend/src/main/java/com/civicfix/media/domain/RepairLocation.java` and `frontend/src/components/currentPlace.ts`.

**Interview questions**

1. *Why only a warning?* Location can be missing, wrong or faked. Refusing honest work would be worse than showing a hint. The real check is the vote of the reporters.
2. *Why do you subtract the accuracy?* The phone says "I am here, give or take 60 m". We warn only if the worker was too far away even in the best case.
3. *Why store the distance and not the place?* The distance is all we need. A list of where workers have been would be private data that could leak.

## 18. Honest numbers on the dashboard

**Problem.** A dashboard can lie without a single wrong number. "100% verified" sounds great, but not if only one issue was closed. And if nobody answered whether a repair is good, that is not a success.

**Our solution.** Four rules:

- "Closed, not verified" has its own count and lowers the rate: rate = verified / (verified + not verified).
- Fewer than 10 closed issues: the server sends no rate, and the page says "Not enough data yet".
- We show the **median** repair time (the middle one), not the average.
- The department comes from the admin's account, never from the request, so nobody can ask for another one.

**Example.** Five repairs take 1, 2, 2, 3 and 92 days. The average is 20 days, which describes none of them. The median is 2 days.

**Read.** `backend/src/main/java/com/civicfix/analytics/domain/AnalyticsService.java` and `backend/src/main/java/com/civicfix/analytics/data/AnalyticsQueries.java`.

**Interview questions**

1. *Why count in SQL and not in Java?* Java would first have to load 100,000 issues. The database reads them where they are and sends back a few rows.
2. *Why does the summary use `REPEATABLE_READ`?* It runs several queries. If an issue closes between two of them, the numbers would not fit together. With this setting they all see the same moment.
3. *Why 10?* It is a judgement, not a law. With 10, one more issue moves the rate by at most about 10 points. With 3 it could move by 25. It is one constant, and the page shows it.

## 19. A map with thousands of problems

**Problem.** The browser gets slow with thousands of pins. Before, the map showed the newest 500 and hid the rest, so a street full of old problems looked fine.

**Our solution.** Up to 500 issues, every one gets a pin. Above that, the server lays a grid of 6 by 5 cells over the visible map and sends one number per cell. Tapping a number zooms in. Every issue is always counted.

**Example.** The whole city: 3,950 problems, shown as 30 numbers. Tap "227" and the map zooms in to 181 single pins.

**Read.** `countInBox` in `backend/src/main/java/com/civicfix/issue/data/CivicIssueRepository.java`, and `backend/src/main/java/com/civicfix/publicmap/PublicMapController.java`.

**Interview questions**

1. *Why group on the server and not in the browser?* The browser would first need all the issues. The server sends 30 small rows, however many issues there are.
2. *Why is the middle of a group rounded too?* If a cell has one issue, its middle is the exact place of that issue. Rounding to about 11 m keeps that private.
3. *What is a weakness of a grid?* Its lines are arbitrary: a cluster on a line is split into two numbers. Real clustering avoids that but costs more time.

## 20. Measuring speed

**Problem.** "It feels fast" with 5 issues says nothing about 1,000,000. And an average hides the people who wait.

**Our solution.** A script fills a separate database with 1,000,000 issues and lets 10, 50 or 100 users send requests without a pause. We sort all the times and read **p50** (the middle) and **p95** (95 of 100 were faster). When something is slow, we first find out where the time goes, and only then change code.

**Example.** The map took over 500 ms, but its database queries took only about 45 ms together. An index would have changed nothing. Snapshots of the threads showed Java creating 1,500 hidden exceptions per request, because a column was called `closure_reason` and not `closureReason`. After renaming, p95 fell from 705 to 156 ms.

**Read.** `docs/PERFORMANCE.md`, then `loadtest/run.mjs`, function `measure`.

**Interview questions**

1. *Why p95 and not the average?* 95 requests of 10 ms and 5 of 2 seconds average 110 ms. That looks fine, but every twentieth person waits 2 seconds. p95 and p99 show it.
2. *What is weak about your test?* The load generator, backend and database share one laptop, so they slow each other down and there is no real network. The data is made up. The numbers are good for comparing before and after, not for promising a speed.
3. *Why warm up first?* Java starts slowly and turns the code that runs often into fast machine code. Without a warm-up we would measure the start, not normal work.

## 21. What a spatial index does

**Problem.** "Which open issues are within 30 m of me?" Without help, the database must work out the distance to every open issue in the city.

**Our solution.** A **GiST index** on the location. It puts places into boxes, and those boxes into bigger boxes. The database opens only the boxes that touch the search area, then works out the exact distance for the few issues left.

**Example.** It is like finding a house: you open the map page of the right area, you do not read the whole street list of the city. In our test the index left 3 issues to check instead of about 1,035. The search took 0.14 ms instead of 20 ms.

**Read.** `findOpenNear` in `backend/src/main/java/com/civicfix/issue/data/CivicIssueRepository.java`, and the plans in `loadtest/results/explain-nearby.txt`.

**Interview questions**

1. *Why not a normal index on latitude and longitude?* A normal index sorts by one value first. It finds a thin strip right around the city, and must check everything in it. GiST handles both directions together.
2. *What does `EXPLAIN ANALYZE` show?* The steps PostgreSQL really took, with the rows, the time and the pages read for each step. "Index Scan" against "Seq Scan" shows whether an index was used.
3. *Why not put an index on every column?* Each one takes space and must be updated on every write. Add one when a measured query needs it.

## 22. Signing someone out at once

**Problem.** The server does not store access tokens. It only checks the signature. So after we disable an account or change a password, an old token would still work for up to 15 minutes.

**Our solution.** Each user row has a number, `session_version`. The token carries the number from the moment it was made. Every request compares the two. Disabling the account or changing the password raises the number, so all old tokens stop at once.

**Example.** Your phone and laptop both have a token with version 3. You change the password on the laptop. The database now says 4. The laptop gets a new token with 4. The phone sends 3 and gets 401.

**Read.** `authentication` in `backend/src/main/java/com/civicfix/common/security/SecurityConfig.java`, and `changePassword` in `backend/src/main/java/com/civicfix/identity/domain/AuthService.java`.

**Interview questions**

1. *Then why use a JWT at all?* It is a fair question. We already load the role from the token, but now we also do one lookup by primary key. We pay a very small cost for ending sessions immediately. An app that accepts a short delay can skip the lookup.
2. *Why not keep a list of blocked tokens?* It must be stored, shared and cleaned up. One number per user does the same for all tokens of that user.
3. *Why ask for the current password?* If you leave your phone unlocked, a stranger should not be able to take over the account.

## 23. Login limits shared by all servers

**Problem.** We counted wrong passwords in Java memory. Two servers would each allow the full number. And "check the count, test the password, then add one" has a gap: 100 guesses sent together all pass the check before anyone has counted.

**Our solution.** The count is a row in PostgreSQL. We add one **before** testing the password, with a single `INSERT ... ON CONFLICT DO UPDATE ... RETURNING`. PostgreSQL locks the row, so every attempt gets its own number. If the password is right, we take the attempt back.

**Example.** The limit is 5 and 8 guesses arrive together on two servers. They get the numbers 1 to 8. The ones with 6, 7 and 8 are refused without testing the password.

**Read.** `backend/src/main/java/com/civicfix/identity/domain/LoginAttemptLimiter.java` and its test, which uses two limiters at once.

**Interview questions**

1. *Why not Redis?* It would work well. But we already have a database that can count safely, and logins are rare. A new server to run needs a better reason.
2. *Why count per account and address together?* If we counted only per account, anyone could lock you out by typing wrong passwords for your email.
3. *Why store a hash of the email and address?* The table only needs to recognise them again. If it leaks, it does not list who tried to log in.

## 24. A report draft that survives

**Problem.** You write a report on the street. The signal drops, or the phone closes the browser. Everything is gone, and you will not write it again.

**Our solution.** Every answer is saved on the device as you go. Text goes to `localStorage`, which holds small strings. Photos go to IndexedDB, a small database in the browser that can hold files. The idempotency key (part 9) is saved too.

**Example.** You press Send. The server saves the report, but the answer gets lost on the way back. You reload and send again with the **same** key. The server sees the key and returns the first report. There is still only one.

**Read.** `frontend/src/features/report/draft.ts` and `usePhotos.ts`.

**Interview questions**

1. *Why two kinds of storage?* `localStorage` only holds text, about 5 MB, and it blocks the page while it writes. IndexedDB holds files and works in the background.
2. *What about privacy on a shared phone?* The draft belongs to one account and is deleted when the report is sent or the person signs out.
3. *What if storage is blocked, as in some private windows?* Then the form still works. It just cannot remember.

## 25. Many pins on one map

**Problem.** 500 pins in one city cover each other. A million would never load.

**Our solution.** Two levels. Up to 500 issues in view: the server sends them all and the browser groups close ones into a number. More than 500: the server divides the view into a grid and sends only a count for each cell.

**Example.** Zoomed out you see "12k". You click, the map zooms in, and it splits into smaller numbers, then into single pins.

**Read.** `frontend/src/features/map/IssuePins.tsx`, and the grid query in `backend/src/main/java/com/civicfix/issue/data/CivicIssueRepository.java`.

**Interview questions**

1. *Why not always count on the server?* For a few pins, one answer from the server is enough for many zoom steps. The browser regroups them without a new request.
2. *Why not always in the browser?* It would have to download every issue first.
3. *What does the number stand for?* All matching issues in that place, not only the ones that were loaded.

## 26. Light and dark from one set of names

**Problem.** If each screen picks its own colours, dark mode means changing every screen, and some text becomes unreadable.

**Our solution.** Screens only use names such as `surface`, `ink` and `primary`. One file gives each name a light and a dark value. A test calculates the contrast of every pair of text and background in both.

**Example.** `bg-surface text-ink` is white with near-black text by day, and dark blue with near-white text at night. The component does not change.

**Read.** `frontend/src/index.css`, `frontend/public/theme.js` and `frontend/src/tokens.test.ts`.

**Interview questions**

1. *Why is theme.js a separate script at the top?* It must run before the first paint, or the page flashes white. It is a file because our security policy forbids scripts written inside the HTML.
2. *What is a contrast of 4.5 to 1?* The accessibility rule (WCAG AA) for normal text. It compares how bright two colours look.
3. *Why not just invert everything?* Photos would look wrong and status colours would lose their meaning. We only do that to the map pictures.

## 27. Making a million rows fast

**Problem.** With 100,000 issues everything felt quick. With 1,000,000, a word search took 20 seconds and the dashboard almost 3.

**Our solution.** First measure, then change one thing, then measure again. There were four kinds of fixes:

1. **An index in the order of the list.** To show the top 20, PostgreSQL walks along the index and stops after 20. Without it, it sorts everything.
2. **Do not ask for what nobody needs.** Counting 740,112 issues takes a second. We stop counting at 10,000 and say "More than 10,000".
3. **Group small steps.** The hourly job sends 100 updates together. Before, each made its own trip to the database.
4. **Lock less.** Reports waited in one line per category. Now only neighbours wait for each other.

**Example.** A prepared query can keep one plan for all values. The plan that is right for a street took 510 ms for the whole city. The right plan took 3 ms. We tell PostgreSQL to plan with the real values each time.

**Read.** `backend/src/main/resources/db/migration/V7__one_million_issues.sql` and "What was slow" in `docs/PERFORMANCE.md`.

**Interview questions**

1. *Why not add an index on every column?* Every index must be updated with every write and takes space. We only added those that a measured query uses.
2. *How do you find out why something is slow?* `EXPLAIN ANALYZE` shows what the database does. A thread snapshot (`jstack`) shows what Java does. If neither is busy, something is waiting, for example for a lock.
3. *Where does your system break?* On my laptop at about 200 requests a second. The processor is full, and more users only wait longer. The next step would be a separate machine for the database.

## 28. Remembering expensive numbers

**Problem.** The dashboard needs every issue, so no index helps. With a million issues it takes over a second, and each visitor would start that work again.

**Our solution.** The server remembers the answer, for 20 times as long as the work took, and never longer than a minute. So the work takes at most a twentieth of the time. A quick answer (under 100 ms) is not kept. When an answer is due, people still get the old one while **one** thread works out the new one.

**Example.** The numbers took 1.4 seconds. They are kept for 28 seconds. A visitor after 30 seconds gets the old numbers at once and starts the work. The next visitor sees the new ones.

**Read.** `backend/src/main/java/com/civicfix/common/memory/Remembered.java` and its test `RememberedTest.java`.

**Interview questions**

1. *What happens when 100 people ask and nothing is remembered yet?* One does the work and the other 99 wait for that same answer. Without this, 100 slow queries would start together. That is called a cache stampede.
2. *Why not Redis?* It would be one more program to run. Each server can remember these few numbers itself. Two servers may then differ for up to a minute, which is fine for a dashboard.
3. *When must you not use a cache?* When a decision depends on it. Votes, permissions and duplicate checks always ask the database.

## 29. Two servers, one truth

**Problem.** If two copies of the server run, something kept in the memory of one is unknown to the other. A login limit of 5 becomes 10. A Java lock stops nobody on the other server.

**Our solution.** Everything that must be true for all is in PostgreSQL: locks, unique keys, counters. A script starts two servers on one database and lets them compete.

**Example.** Four people report one new pothole at the same moment, two on each server. One issue is opened, and three people are asked whether it is the same one. This was repeated at 25 places.

**Read.** `loadtest/two-servers.mjs`.

**Interview questions**

1. *What lets you add servers easily?* They are **stateless**: any server can answer any request, because sign-in is a signed token and the data is in the database.
2. *What would you still have to change?* The photos are in a folder that both servers must see. With servers on different machines, they need shared storage.
3. *How do two servers share a job without doing it twice?* Each takes rows with `FOR UPDATE SKIP LOCKED` and leaves out those the other one holds. A unique key is the safety net.

## 30. The whole app with one command

**Problem.** Someone who finds the project on GitHub should not have to install Java, Node and a database, or invent passwords. And no password may be in Git.

**Our solution.** `docker compose up` builds three containers: nginx with the website, the backend, and the database. Before them, a tiny container makes random passwords and stores them in a Docker volume. Later starts find them there and change nothing.

**Example.** The database starts and says "healthy" only when it answers. Only then does the backend start. Only when the backend is healthy does nginx start. So nobody sees an error page during the start.

**Read.** `compose.yaml`, `scripts/make-secrets.sh` and `frontend/nginx.conf.template`.

**Interview questions**

1. *Why is nginx in front?* The browser sees one address for the website and the API, so the sign-in cookie works without special rules. nginx also compresses files and sends the security headers.
2. *Why build in one image and run in another?* The build needs the JDK and Maven, running needs only Java. The second image is smaller and has less in it to attack.
3. *What did you find in the logs?* nginx wrote whole addresses into its log, and the nearby search has the person's position in the address. Now the log leaves out everything after the question mark.

## 31. A backup you can trust

**Problem.** Many people make backups. Few have ever restored one. A backup that was never restored is only a hope.

**Our solution.** One script saves the database and the photos, with a checksum for each file. Another checks them and restores into a **new** database. Only when that has worked are the names swapped. The old database stays.

**Example.** We restored a backup into a second, empty installation and compared checksums of the tables and all 241 photos: identical. Then we changed one byte in a backup. The restore refused it.

**Read.** `scripts/backup.sh` and `scripts/restore.sh`.

**Interview questions**

1. *Why save the database first and the photos second?* A photo file is written before its row. So every row in the database copy has its file in the later photo copy.
2. *Why not restore over the old database?* If the backup breaks halfway, you would have neither the old nor the new one.
3. *Why does the backup get its final name last?* If the computer stops in the middle, the unfinished folder keeps another name, so nobody mistakes it for a good backup.

## 32. Testing like a person

**Problem.** Each part can pass its own tests, and the whole can still fail: a wrong address in nginx, a cookie the browser refuses, a button that never appears.

**Our solution.** A few tests use a real browser on the real app in Docker. The main one plays four people: a citizen reports, an admin reviews and assigns, a worker repairs, the citizen disputes, it is repaired again and confirmed, and a visitor looks at the result.

**Example.** The first version waited for the words "Under review" after the dispute. The timeline already showed them, from before. So the test ran on too early and failed. Now it waits for "Thank you. The issue is open again."

**Read.** `frontend/e2e/journey.spec.ts` and `frontend/e2e/run.mjs`.

**Interview questions**

1. *Why only two browser tests, and over 500 others?* Browser tests are slow and break easily. Small tests check the many rules. Browser tests check that the parts fit together.
2. *What makes a browser test unreliable?* Waiting for the wrong thing, or for a fixed time. Wait for something that is only true when the step is done.
3. *How do the tests not touch real data?* They start their own copy with its own database and port, and remove it afterwards.
