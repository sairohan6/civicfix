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

**Our solution.** Before opening an issue, take a lock for that category in PostgreSQL. Only one person per category gets through at a time. The other waits until the first transaction has finished, and **then** searches. Now the search finds the first issue, and we ask: "Is it the same one?" We never decide that ourselves.

**Example.**

1. Asha gets the lock. Ravi waits.
2. Asha's search finds nothing. Her issue is saved, and the commit releases the lock.
3. Ravi's turn. His search finds Asha's issue, so he gets a 409 answer with that issue in it.
4. Ravi says "same problem" and joins it, or says "different" and sends again.

**Read.** `backend/src/main/java/com/civicfix/report/domain/DuplicateGuard.java`, then its test `DuplicateGuardTest.java`.

**Interview questions**

1. *Why not use Java's `synchronized`?* It ends when the method returns, which is before the commit, so the next person still would not see the new issue. It also works in only one copy of the application.
2. *Why search after taking the lock and not before?* A search made before waiting is out of date by the time the wait ends. It would miss the issue we were waiting for.
3. *What is the weakness of locking the whole category?* Two people reporting potholes in different parts of town also wait for each other, for a moment. That is fine for a campus. For a city, lock small map squares instead.

## 5. Pressing Send twice

**Problem.** Your phone sends a report, but the answer is lost because the signal drops. You press Send again. Without care, that is two reports.

**Our solution.** The form makes one random **idempotency key** when it opens and sends it every time. The database allows each key once per person. If the key is already there, the server returns the first result.

**Example.** The first try saves report 12, but the answer is lost. The second try has the same key, so the server answers "report 12" and saves nothing new.

**Read.** `backend/src/main/java/com/civicfix/report/domain/ReportService.java`, method `submit`.

**Interview questions**

1. *What does "idempotent" mean?* Doing it many times has the same effect as doing it once.
2. *Why is a check before saving not enough?* Two copies can both check before either is saved. The unique rule in the database is what decides; the check only makes the usual case quick.
3. *Why make the key when the form opens, not when Send is pressed?* A new key on each press would make every retry look like a new report.
