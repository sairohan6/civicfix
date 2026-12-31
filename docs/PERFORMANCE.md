# Performance

Measured on 31 December 2026 on one laptop. The load generator, the backend and the database all shared that laptop, so these numbers compare designs with each other. They do not predict a real server, where the network adds time and other programs do not take any.

**In short:** with 1,000,000 issues and 10 people working at the same time, 95 of 100 requests are answered within **193 ms** (before: 1,286 ms; the target is 300 ms). The laptop handles about 200 requests a second. With 50 or 100 people at once it is full, and the target is missed: see "Where it breaks".

## One million issues, one kind of request at a time

1,000,000 issues, 1,827,982 reports, 10 users who each send the next request as soon as the last one is answered. Times are in milliseconds. **p50**: half of the requests were faster. **p95**: 95 of 100 were faster.

| Request | p50 before | p95 before | Requests/s before | p50 after | p95 after | Requests/s after | p95 under 300 ms |
|---|---|---|---|---|---|---|---|
| Nearby search | 21.7 | 55.2 | 383 | 13.7 | **21.3** | 710 | yes |
| Map, first view | 1,328.6 | 2,627.4 | 7 | 35.0 | **64.6** | 256 | yes |
| Map, first view with closed issues | about 1,100 (one user) | not measured | | 35.9 | **49.4** | 267 | yes |
| Map, zoomed in | 61.5 | 274.3 | 109 | 30.9 | **79.5** | 292 | yes |
| Admin queue | 150.0 | 280.3 | 63 | 61.0 | **84.0** | 158 | yes |
| Admin queue, all statuses | 1,062.4 | 2,469.2 | 8 | 67.2 | **107.6** | 140 | yes |
| Admin queue, word search | 20,076.9 | 22,227.1 | 0.5 | 119.9 | **173.7** | 81 | yes |
| Dashboard | 1,457.1 | 2,825.8 | 6 | 15.8 | **22.1** | 609 | yes |
| Start page numbers | 572.0 | 1,187.2 | 14 | 2.4 | **4.9** | 3,648 | yes |
| One issue | 8.0 | 11.2 | 1,222 | 10.4 | 19.2 | 884 | yes |
| My reports | 350.7 | 717.4 | 23 | 23.2 | **41.2** | 388 | yes |
| Sending a report with a photo | 393.0 | 621.3 | 22 | 245.1 | **440.6** | 36 | **not always** |

No request failed, except 7 of 450 reports in the last run: the test picks citizens at random, and some had reached the limit of 10 reports an hour.

**Sending reports is borderline.** Three runs with the final code gave a p95 of 212, 290 and 441 ms. Ten people who send photos without a pause, 36 to 65 a second, fill the processor with photo cleaning.

**Read small differences as noise.** "One issue" was not changed, and its p95 still moved from 11 to 19 ms.

## People browsing while others report

A mix of all of it: 30% zoomed map, 10% first map view, 15% nearby search, 15% single issues, 10% my reports, 8% queue, 2% dashboard, and 10% new reports with a photo. Nobody pauses, so 10 users here are many more than 10 real people.

| Users at once | p50 before | p95 before | Requests/s before | p50 after | p95 after | Requests/s after |
|---|---|---|---|---|---|---|
| 10 | 114.5 | 1,285.9 | 38 | 23.3 | **192.6** | 212 |
| 50 | 902.8 | 2,343.7 | 43 | 138.5 | **1,075.4** | 191 |
| 100 | 2,162.7 | 4,169.0 | 38 | 354.8 | **1,570.3** | 192 |

### Where it breaks, and why

From 10 to 100 users the number of requests per second stays about the same. So the laptop is already full at 10, and more users only wait longer.

- **It is the processor.** It was at 100% with 50 and 100 users. The backend used about 5.4 cores and the database about 5.8. The rest went to the load generator and Docker's network.
- **It is not the number of database connections.** With 25 instead of 10, 50 users got the same answer times.
- **Reports suffer most**: a p95 of 1,432 ms at 50 users and 2,418 ms at 100. Reading and writing a photo is pure calculation, and a report also makes about 15 small database calls, each of which waits its turn for the processor.
- At 50 users, everything except reports and the wide map stays near or under 300 ms (dashboard 184, single issue 149, queue 239, zoomed map 406, first map view 453).

The next step would be hardware: the database on its own machine, then a second copy of the backend. Redis would not help, because the repeated numbers already come from memory and the rest is work that has to be done.

## What was slow, and what fixed it

One change at a time, each measured. Schema changes are in `V7__one_million_issues.sql`.

1. **My reports: 717 to 22 ms.** Finding the photos of a report read the whole photo table. *Fix:* an index on `image (report_id)`.
2. **Word search: 22,227 to 174 ms.** PostgreSQL searched the words again for every issue it looked at. *Fix:* find the matching reports once (`with … as materialized`), then their issues.
3. **Queue over all statuses: 2,469 to 65 ms.** Sorting a million rows for 20 of them, and counting them all for "page 1 of 50,000". *Fix:* two indexes in the order of the list, and counting stops at 10,000. The page then says "More than 10,000 issues".
4. **Dashboard and start page: 2,826 to 43 ms, 1,187 to 2 ms.** These have to look at every issue, so no index helps. *Fix:* the server remembers the answer for 20 times as long as it took to work out, and never longer than a minute. An answer that takes under 100 ms is not kept, so a small installation always shows the numbers of this moment.
5. **Map: 2,627 to 53 ms**, in three steps:
   - Wide views add up remembered counts of small squares (550 m) instead of the issues themselves.
   - That alone gave only 1,504 ms. A thread snapshot showed the time going into reading 78,000 rows through Spring Data's row objects, which use reflection. Copied into plain records: 836 ms.
   - PostgreSQL reused one query plan for every map view, and a plan that suits a street took 510 ms for the city instead of 3 ms. *Fix:* `plan_cache_mode = force_custom_plan`, and an index that holds only unfinished issues.
6. **Reports: 621 to between 212 and 441 ms**, in three steps:
   - Reports waited for each other, because the duplicate check locked the whole category. It now locks only the map squares around the place.
   - The server wrote every form field to a file on disk for a moment. Parts under 1 MB now stay in memory. That doubled the reports per second.
   - A pixel layout that the JPEG encoder reads faster saves about a quarter of its time.
7. **The hourly priority job: over 2 minutes to about 30 seconds** for 68,000 open issues, by sending the updates in groups of 100.

Two mistakes in the measuring itself were found on the way. The test photos were in a folder that OneDrive synced, which took up to two processor cores. And Java was still compiling its code after a restart. The test files now live in the temporary folder, and `restart` warms everything up first. The numbers before the changes were taken without this, so for reports, where these effects are largest, part of the gain may come from the better measuring.

## Two copies of the backend

`node loadtest/two-servers.mjs` starts two backends on one empty database and checks what they do at the same moment. All checks passed:

| What happens | Result |
|---|---|
| 4 people report one new problem, two on each server, at 25 places | 25 issues; the other 75 are asked "is it the same one?" |
| A phone sends 10 reports twice, once to each server | 10 reports stored |
| 2 of 3 reporters confirm a repair at once, for 40 repairs | 40 closed as verified, each closed once |
| Both look for overdue issues at the same moment, 300 issues with two levels | 600 escalations, nobody told twice, and both servers did part of the work |
| 20 wrong passwords at once, half on each server | 5 tried, 15 refused |

It works because every lock, limit and unique key is in PostgreSQL and none is in Java's memory. Two things are not shared: the remembered dashboard numbers, so two servers can differ by up to a minute, and the photos, which both servers must find in the same folder.

## What the spatial index changes

Nearby search, first with the index `ix_issue_location` and then without:

| | p50 | p95 | Requests/s |
|---|---|---|---|
| 100,000 issues, with the index | 8.0 | 13.0 | 1,208 |
| 100,000 issues, without it | 74.0 | 114.8 | 134 |
| 1,000,000 issues, with the index | 15.9 | 28.1 | 591 |
| 1,000,000 issues, without it | 766.7 | 1,157.8 | 12 |

At 100,000 issues it was a comfort. At 1,000,000 the target depends on it. `EXPLAIN ANALYZE` of one search shows why ([full plans](../loadtest/results/explain-nearby.txt)): with the index PostgreSQL reads 27 pages of 8 kB and looks at 6 issues. Without it, it reads about 21,000 pages and looks at 80,000. The index sorts places into boxes inside boxes, so whole parts of the city are skipped.

## Before: 100,000 issues

The first load test, with one tenth of the data and 10 users (p95 in ms):

| Request | Before | After |
|---|---|---|
| Nearby search | 37.0 | 20.9 |
| Map, first view | 705.3 | 156.1 |
| Map, zoomed in | 526.3 | 36.5 |
| Admin queue | 259.0 | 43.2 |
| Dashboard | 243.9 | 196.9 (not changed) |

The map was slow for a reason that no index could fix. A column was called `closure_reason`, and Java read it with `getClosureReason()`. For each of three such columns in each of 501 rows, Hibernate threw an exception that Spring Data caught and never logged. Naming the columns like the getters solved it. The queue asked for `n.id in (…) or r.id in (…)` across two copies of the issue table, which no index can answer. Two queries joined with `union` can use one each.

## The laptop and the settings

- 13th Gen Intel Core i7-1360P (12 cores, 16 threads), 15.7 GB RAM with only about 1 GB free, WD PC SN740 1 TB SSD
- Windows 11 Home, "Balanced" power plan, on mains power. An editor, a browser and OneDrive were running.
- PostgreSQL 18.7 with PostGIS 3.7.0, standard settings (`shared_buffers` 128 MB), in Docker (WSL, up to 16 CPUs and 7.6 GB)
- Backend: Java 21, `-Xmx512m`, 10 database connections. Load generator: Node 26.
- Every request type ran for 4 s without being measured, then in three rounds of 4 s. The mix ran for 15 s per number of users. Failed requests count in the times too.
- Requests use a fixed random seed, except reports: the same people reporting again would reach their limit.

## The data

`loadtest/seed.sql` always creates the same issues. Only the dates move, because they count back from today. With 1,000,000 issues the database has 1.9 GB, and filling it takes about 8 minutes. Memory was not a problem.

- 75% lie around 60 busy places in Hyderabad, some much busier than others. The rest is spread over the city. They cover two years.
- 80,000 are open, 6,000 wait for confirmation, 824,000 are closed as verified or unverified, 40,000 are merged and 62,000 rejected.
- Most open issues are overdue. A real city should look better; for the queue and nearby search this is the harder case.
- Reports, photos (rows only, without files), assignments and history are filled in too.

## Repeat it

It needs Docker, Node and JDK 21. It creates its own database container (`civicfix-loadtest-db`, port 5433, random password) and its own backend (port 8082). It never opens `.env` or the real database on port 5432.

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
cd backend; .\mvnw -DskipTests package; cd ..
node loadtest/run.mjs up                              # about 12 minutes; "up 100000" is much faster
node loadtest/run.mjs measure my-run                  # about 3 minutes, writes loadtest/results/my-run.json
node loadtest/run.mjs measure my-run report nearby    # only these two
node loadtest/run.mjs crowd my-crowd                  # 10, 50 and 100 users, about 1 minute
node loadtest/run.mjs compare-index my-index-run
node loadtest/run.mjs explain                         # writes loadtest/results/explain-nearby.txt
node loadtest/run.mjs down                            # removes the container and all its data
node loadtest/two-servers.mjs                         # two backends, about 1 minute, cleans up after itself
```

After a change in the backend: build it, then `node loadtest/run.mjs restart`, then measure.

Close other programs first. The raw numbers of this page are in `loadtest/results`: 1 to 3 with 100,000 issues, 4 to 8 with 1,000,000.
