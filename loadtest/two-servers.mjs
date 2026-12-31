// Proves that two copies of the backend can share one database: node loadtest/two-servers.mjs
// Build the backend first (cd backend; .\mvnw -DskipTests package). Needs Node, Docker and JDK 21. About a minute.
//
// Safety: it creates its own database container on port 5436 and its own backends on 8083 and 8084, and
// removes them at the end. It never reads .env or connects to port 5432.
import { execFileSync, spawn } from 'node:child_process'
import { createHmac, randomBytes, randomUUID } from 'node:crypto'
import { mkdtempSync, openSync, readdirSync, readFileSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const here = import.meta.dirname
const container = 'civicfix-two-servers-db'
const ports = [8083, 8084]
const secret = () => randomBytes(24).toString('hex')
const dbPassword = secret()
const jwtSecret = secret()
const sleep = (ms) => new Promise((done) => setTimeout(done, ms))
const photo = readFileSync(join(here, 'photo.jpg'))

function sql(input) {
  return execFileSync('docker', ['exec', '-i', container, 'psql', '-U', 'two', '-d', 'two', '-v', 'ON_ERROR_STOP=1', '-qAt'],
    { input, encoding: 'utf8' }).trim()
}

async function waitFor(what, check, seconds = 90) {
  for (let i = 0; i < seconds * 2; i++) {
    try {
      if (await check()) return
    } catch { /* not ready yet */ }
    await sleep(500)
  }
  throw new Error(`${what} took longer than ${seconds} s`)
}

const target = join(here, '..', 'backend', 'target')
const jar = join(target, readdirSync(target).find((name) => /^civicfix.*\.jar$/.test(name)))
const work = mkdtempSync(join(tmpdir(), 'civicfix-two-'))

function startServer(port) {
  const java = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, 'bin', 'java') : 'java'
  const log = openSync(join(work, `${port}.log`), 'a')
  return spawn(java, ['-Xmx384m', '-jar', jar], {
    cwd: work,
    stdio: ['ignore', log, log],
    env: {
      ...process.env, SERVER_PORT: port, DB_HOST: '127.0.0.1', DB_PORT: 5436, POSTGRES_DB: 'two', POSTGRES_USER: 'two',
      POSTGRES_PASSWORD: dbPassword, JWT_SECRET: jwtSecret, FIRST_ADMIN_EMAIL: '', MEDIA_DIR: join(work, 'uploads'),
      CIVICFIX_ESCALATION_CRON: '*/2 * * * * *', // both servers run the job every two seconds, at the same moment
    },
  })
}

/** The people below have no password, so the script signs their tokens itself. It knows its own secret. */
function token(id) {
  const part = (value) => Buffer.from(JSON.stringify(value)).toString('base64url')
  const now = Math.floor(Date.now() / 1000)
  const text = `${part({ alg: 'HS256' })}.${part({ iss: 'civicfix', sub: String(id), iat: now, exp: now + 600, role: 'CITIZEN', ver: 0 })}`
  return `${text}.${createHmac('sha256', jwtSecret).update(text).digest('base64url')}`
}

const url = (server, path) => `http://127.0.0.1:${ports[server % 2]}/api/v1${path}`

function report(server, person, lat, lng, key = randomUUID()) {
  const form = new FormData()
  for (const [name, value] of Object.entries({ categoryId: pothole, latitude: lat, longitude: lng, description: 'Two servers at once.' })) form.append(name, value)
  form.append('photos', new Blob([photo], { type: 'image/jpeg' }), 'a.jpg')
  return fetch(url(server, '/reports'), { method: 'POST', body: form, headers: { Authorization: `Bearer ${token(person)}`, 'Idempotency-Key': key } })
}

let failed = false
function check(what, real, expected) {
  const ok = JSON.stringify(real) === JSON.stringify(expected)
  failed ||= !ok
  console.log(`${ok ? 'OK    ' : 'WRONG '} ${what}: ${JSON.stringify(real)}${ok ? '' : `, expected ${JSON.stringify(expected)}`}`)
}
const tally = (values) => Object.fromEntries(Object.entries(Object.groupBy(values, String)).map(([key, all]) => [key, all.length]))

let pothole
let servers = []
try {
  execFileSync('docker', ['run', '-d', '--name', container, '-p', '127.0.0.1:5436:5432', '-e', 'POSTGRES_USER=two', '-e', 'POSTGRES_DB=two',
    '-e', 'POSTGRES_PASSWORD', 'postgis/postgis:18-3.7'], { env: { ...process.env, POSTGRES_PASSWORD: dbPassword }, stdio: 'pipe' })
  await waitFor('The database', () => execFileSync('docker', ['exec', container, 'pg_isready', '-h', '127.0.0.1', '-U', 'two'], { stdio: 'pipe' }))
  servers = ports.map(startServer) // together, so both try to create the tables as well
  for (const port of ports) await waitFor(`The backend on ${port}`, async () => (await fetch(`http://127.0.0.1:${port}/actuator/health`)).ok)

  pothole = sql(`select id from category where name ilike '%pothole%' limit 1`)
  sql(`insert into app_user (id, full_name, email, password_hash, role) overriding system value
         select 1000 + n, 'Person ' || n, 'p' || n || '@two.invalid', '-', 'CITIZEN' from generate_series(1, 400) n;
       insert into app_user (id, full_name, email, password_hash, role, department_id) overriding system value
         select 2001, 'Admin', 'admin@two.invalid', '-', 'DEPT_ADMIN', department_id from category where id = ${pothole};
       insert into app_user (id, full_name, email, password_hash, role) overriding system value values (2002, 'Super', 'super@two.invalid', '-', 'SUPER_ADMIN')`)

  // 1. Four people report the same new pothole at once, two on each server. This happens at 25 places.
  let person = 1001
  const answers = []
  for (let place = 0; place < 25; place++) {
    const sent = [0, 1, 2, 3].map((n) => report(n, person++, 17.3 + place * 0.02, 78.4))
    answers.push(...(await Promise.all(sent)).map((r) => r.status))
  }
  check('4 people report one new problem, at 25 places', tally(answers), { 201: 25, 409: 75 })
  check('issues opened', sql('select count(*) from civic_issue'), '25')

  // 2. A phone sends the same report twice, once to each server.
  const twice = []
  for (let i = 0; i < 10; i++) {
    const key = randomUUID()
    twice.push(...(await Promise.all([0, 1].map((n) => report(n, 1201 + i, 17.3 + i * 0.02, 78.5, key)))).map((r) => r.status < 300))
  }
  check('10 reports sent twice, all answered', tally(twice), { true: 20 })
  check('and stored once', sql(`select count(*) from report where reporter_id between 1201 and 1210`), '10')

  // 3. Three people reported. Two of them confirm the repair at once: together they are the majority.
  sql(`with fixed as (insert into civic_issue (category_id, department_id, location, status, resolution_round, resolved_at, due_at)
         select id, department_id, ST_SetSRID(ST_MakePoint(78.6, 17.3 + n * 0.01), 4326)::geography, 'RESOLVED', 1, now(), now() + interval '1 day'
         from category, generate_series(1, 40) n where id = ${pothole} returning id)
       insert into report (issue_id, reporter_id, description, location, idempotency_key, created_at)
         select id, 1300 + p, 'Seen by several people.', ST_SetSRID(ST_MakePoint(78.6, 17.3), 4326)::geography, gen_random_uuid(), now() - interval '1 day' from fixed, generate_series(1, 3) p`)
  const votes = []
  for (const issue of sql(`select id from civic_issue where status = 'RESOLVED'`).split('\n')) {
    votes.push(...(await Promise.all([0, 1].map((n) => {
      const form = new FormData()
      form.append('confirmed', 'true')
      form.append('round', '1')
      return fetch(url(n, `/issues/${issue}/verification`), { method: 'POST', body: form, headers: { Authorization: `Bearer ${token(1301 + n)}` } })
    }))).map((r) => r.status))
  }
  check('2 of 3 reporters confirm at once, for 40 repairs', tally(votes), { 204: 80 })
  check('closed as verified', sql(`select count(*) from civic_issue where closure_reason = 'CITIZEN_VERIFIED'`), '40')
  check('and closed once each', sql(`select count(*) from status_history where to_status = 'CLOSED'`), '40')

  // 4. 300 issues are far overdue. Both servers look for them at the same moments.
  sql(`insert into civic_issue (category_id, department_id, location, due_at, created_at)
       select id, department_id, ST_SetSRID(ST_MakePoint(78.7, 17.3 + n * 0.001), 4326)::geography, now() - interval '100 days', now() - interval '120 days'
       from category, generate_series(1, 300) n where id = ${pothole}`)
  await waitFor('The escalations', () => sql('select count(*) from escalation') === '600', 60)
  await sleep(4500) // two more runs, which must change nothing
  check('escalations of 300 overdue issues, two levels each', sql('select count(*) from escalation'), '600')
  check('people told twice about one level', sql(`select count(*) from (select 1 from notification
    group by user_id, issue_id, type, message having count(*) > 1) x`), '0')
  const shares = ports.map((port) => (readFileSync(join(work, `${port}.log`), 'utf8').match(/Escalated issue/g) ?? []).length)
  check(`both servers did part of the work (${shares.join(' + ')})`, shares.every((n) => n > 0) && shares[0] + shares[1] === 600, true)

  // 5. Someone guesses a password 20 times at once, half on each server. Five guesses are allowed.
  const post = (server, path, body) => fetch(url(server, path), { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })
  await post(0, '/auth/register', { fullName: 'Asha', email: 'asha@two.invalid', password: secret() })
  const guesses = await Promise.all(Array.from({ length: 20 }, (_, n) => post(n, '/auth/login', { email: 'asha@two.invalid', password: `wrong guess ${n}` })))
  check('20 password guesses', tally(guesses.map((r) => r.status)), { 401: 5, 429: 15 })
} catch (error) {
  failed = true
  console.error(error.message)
} finally {
  for (const server of servers) server.kill()
  await sleep(1500)
  execFileSync('docker', ['rm', '-f', '-v', container], { stdio: 'pipe' })
  if (failed) console.error(`Logs: ${work}`)
  else rmSync(work, { recursive: true, force: true })
}
process.exit(failed ? 1 : 0)
