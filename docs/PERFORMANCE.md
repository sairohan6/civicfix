# Performance

Measured on 31 December 2026 on one laptop. The load generator, the backend and the database all shared that laptop, so these numbers compare designs with each other. They do not predict a real server, where the network adds time and other programs do not take any.

## Results

100,000 issues, 181,612 reports, 10 users who each send the next request as soon as the last one is answered. Times are in milliseconds. **p50**: half of the requests were faster. **p95**: 95 of 100 were faster.

Section 4 of `DESIGN.md` sets one target: p95 under 300 ms for nearby search. The same limit is used here for the others.

| Request | p50 before | p95 before | Requests/s before | p50 after | p95 after | Requests/s after | Errors | Under 300 ms |
|---|---|---|---|---|---|---|---|---|
| Nearby search | 12.2 | 37.0 | 636 | 9.7 | **20.9** | 924 | 0 | yes |
| Public map, first view | 567.7 | **705.3** | 17 | 98.0 | **156.1** | 96 | 0 | missed, then fixed |
| Public map, zoomed in | 46.2 | **526.3** | 76 | 9.0 | **36.5** | 760 | 0 | missed, then fixed |
| Admin queue | 171.1 | 259.0 | 55 | 30.3 | **43.2** | 317 | 0 | yes |
| Dashboard | 167.7 | 243.9 | 63 | 129.4 | **196.9** | 75 | 0 | yes |

Nothing in the dashboard changed between the two runs. Its p95 still moved from 244 to 197 ms, so **differences of about 20% are noise** on this laptop. The other improvements are far larger than that, except nearby search: do not read its change as a result.

## What was slow, and why

### The public map: hidden exceptions

The two database queries took about 25 and 20 ms, but the request took more than 500 ms. So the time was not in the database. Snapshots of the running threads (`jstack`) showed 35 of 40 creating an exception.

The query named a column `closure_reason`, and Java read it with `getClosureReason()`. Spring Data first looked for `closureReason`. Hibernate answered with an exception, Spring Data caught it and tried `closure_reason`, and that worked. Nothing was ever logged. But three columns times 501 rows is about 1,500 exceptions for one map, and each one records the whole call stack.

**Fix:** name the columns like the getters, `closure_reason as closureReason`, in all native queries. No index and no cache was needed.

### The admin queue: "or" across two tables

It met the limit, but one part took about 50 ms of database time: finding new reports where a repair was marked as finished. It asked for `n.id in (…) or r.id in (…)`, where `n` and `r` are two copies of the issue table. No index can answer that, so PostgreSQL compared every open issue with every repaired one, about 800,000 pairs.

**Fix:** two queries joined with `union`. Each starts from the 20 issues on the page and uses the spatial index for the other side.

### Not changed: the dashboard

It reads all 100,000 rows twice, once to count and once for the median. That grows with the data: at 200,000 issues it would probably miss 300 ms. A cache of one minute would be the next step. It is not needed yet.

## What the spatial index changes

Nearby search, measured right after each other, first with the index `ix_issue_location` and then without:

| | p50 | p95 | Requests/s | Errors |
|---|---|---|---|---|
| With the index | 8.0 | 13.0 | 1,208 | 0 |
| Without it | 74.0 | 114.8 | 134 | 0 |

About nine times as many requests per second. `EXPLAIN ANALYZE` of one search shows why ([full plans](../loadtest/results/explain-nearby.txt)):

| | With the index | Without it |
|---|---|---|
| How candidates are found | `Bitmap Index Scan on ix_issue_location`: only issues whose place touches a small box around the point | All open issues, through the index on the deadline |
| Exact distance worked out for | 3 issues | about 1,035 issues, every open one of that category |
| Pages of 8 kB read | 11 | 1,553 |
| Execution time | 0.14 ms | 19.9 ms |

The index sorts places into boxes inside boxes, so PostgreSQL can skip whole parts of the city. Without it, the work grows with the number of open issues in the city. With it, the work depends only on how many issues are near the point.

To be fair: even without the index this search stays under 300 ms with this data, because another index already leaves out the closed issues. The index gives room to grow; it did not rescue the target.

## The laptop and the settings

- 13th Gen Intel Core i7-1360P (12 cores, 16 threads), 15.7 GB RAM with only about 1 to 1.5 GB free, WD PC SN740 1 TB SSD
- Windows 11 Home, "Balanced" power plan, on mains power. An editor, a browser and OneDrive were running.
- PostgreSQL 18.7 with PostGIS 3.7.0, standard settings (`shared_buffers` 128 MB), in Docker (WSL, up to 16 CPUs and 7.6 GB)
- Backend: Java 21, `-Xmx512m`, 10 database connections. Load generator: Node 26.
- Every request type ran for 5 s without being measured. Then each was measured in three rounds of 5 s. Failed requests would count in the times too.
- Requests use a fixed random seed: places close to open issues for nearby search, phone and PC map sizes at zoom 12 and 14 to 17, pages 1 to 3 of the queue, and a department admin or super admin.

## The data

`loadtest/seed.sql` always creates the same 100,000 issues. Only the dates move, because they count back from today.

- 75% lie around 60 busy places in Hyderabad, some much busier than others. The rest is spread over the city. They cover two years.
- 6,696 are open, 611 wait for confirmation, 82,510 are closed as verified or unverified, 4,000 are merged and 6,183 rejected.
- Most open issues are overdue. A real city should look better; for the queue and nearby search this is the harder case.
- Reports, photos (rows only, without files), assignments and history are filled in too.

One more observation: when the backend first started on this data, it needed about six minutes to send 12,881 overdue notices. They go out in small groups, so that they do not block other work.

## Repeat it

It needs Docker, Node and JDK 21. It creates its own database container (`civicfix-loadtest-db`, port 5433, random password) and its own backend (port 8082). It never opens `.env` or the real database on port 5432.

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
cd backend; .\mvnw -DskipTests package; cd ..
node loadtest/run.mjs up                              # about 6 minutes
node loadtest/run.mjs measure my-run                  # about 2 minutes, writes loadtest/results/my-run.json
node loadtest/run.mjs compare-index my-index-run
node loadtest/run.mjs explain                         # writes loadtest/results/explain-nearby.txt
node loadtest/run.mjs down                            # removes the container and all its data
```

After a change in the backend: build it, then `node loadtest/run.mjs restart`, then measure.

Close other programs first. The raw numbers of this page are in `loadtest/results`: `1-before.json`, `2-after.json` and `3-spatial-index.json`.
