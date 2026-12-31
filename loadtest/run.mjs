// Load test for CivicFix. How to use it: docs/PERFORMANCE.md. Needs Node, Docker and JDK 21, no packages.
//
// Safety: it creates its own database container with a random password on port 5433, and its own backend
// on port 8082. All SQL goes into that container by name. It never reads .env or connects to port 5432.
import { execFileSync, spawn } from 'node:child_process'
import { createHmac, randomBytes, randomUUID } from 'node:crypto'
import { copyFileSync, existsSync, mkdirSync, openSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import http from 'node:http'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { performance } from 'node:perf_hooks'

const here = import.meta.dirname
// Not in the project: if that is in a synced folder, every test photo would be uploaded during the measurement.
const work = join(tmpdir(), 'civicfix-loadtest')
const stateFile = join(work, 'state.json')
const container = 'civicfix-loadtest-db'
const dbPort = 5433
const appPort = 8082

const users = 10 // at the same time, each sending the next request as soon as the last one is answered
const crowds = [10, 50, 100]
const warmUpMs = 4_000
const rounds = 3
const roundMs = 4_000
const crowdMs = 15_000

const sleep = (ms) => new Promise((done) => setTimeout(done, ms))
const loadState = () => JSON.parse(readFileSync(stateFile, 'utf8'))
const saveState = (state) => writeFileSync(stateFile, JSON.stringify(state))

function sql(input, ...options) {
  return execFileSync('docker',
    ['exec', '-i', container, 'psql', '-U', 'load', '-d', 'civicfix_load', '-v', 'ON_ERROR_STOP=1', '-qAt', ...options],
    { input, encoding: 'utf8', maxBuffer: 1 << 28 }).trim()
}

async function waitFor(what, check, seconds) {
  for (let i = 0; i < seconds; i++) {
    try {
      if (await check()) return
    } catch { /* not ready yet */ }
    await sleep(1000)
  }
  throw new Error(`${what} did not get ready in ${seconds} s. See ${work}`)
}

async function startApp(state) {
  const target = join(here, '..', 'backend', 'target')
  const jar = existsSync(target) && readdirSync(target).find((name) => /^civicfix.*\.jar$/.test(name))
  if (!jar) throw new Error('Build the backend first: cd backend; .\\mvnw -DskipTests package')
  copyFileSync(join(target, jar), join(work, 'app.jar')) // so that a new build is not blocked by this one
  const java = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, 'bin', 'java') : 'java'
  const log = openSync(join(work, 'backend.log'), 'a')
  const app = spawn(java, ['-Xmx512m', '-jar', join(work, 'app.jar')], {
    cwd: work, // so that the app finds no .env beside it
    detached: true,
    stdio: ['ignore', log, log],
    env: {
      ...process.env, SERVER_PORT: appPort, DB_HOST: '127.0.0.1', DB_PORT: dbPort, POSTGRES_DB: 'civicfix_load',
      POSTGRES_USER: 'load', POSTGRES_PASSWORD: state.dbPassword, JWT_SECRET: state.jwtSecret,
      FIRST_ADMIN_EMAIL: '', MEDIA_DIR: join(work, 'uploads'), JAVA_TOOL_OPTIONS: '',
    },
  })
  app.unref()
  saveState(Object.assign(state, { pid: app.pid }))
  await waitFor('The backend', async () => (await request('GET', '/actuator/health')).status === 200, 90)
}

/** The app starts with an hourly job over all open issues. Measuring during it would measure the job too. */
async function waitUntilQuiet() {
  let quiet = 0
  await waitFor('Quiet', () => {
    const busy = sql(`select count(*) from pg_stat_activity where application_name like 'PostgreSQL JDBC%' and state <> 'idle'`) !== '0'
    quiet = busy ? 0 : quiet + 1
    return quiet === 6
  }, 400)
}

async function stopApp(state) {
  if (!state.pid) return
  try {
    process.kill(state.pid)
    await sleep(1500)
  } catch { /* already stopped */ }
  saveState(Object.assign(state, { pid: null }))
}

const agent = new http.Agent({ keepAlive: true, maxSockets: 256 })

function request(method, path, { token, body, headers = {} } = {}) {
  return new Promise((resolve, reject) => {
    if (token) headers.Authorization = `Bearer ${token}`
    if (body && !Buffer.isBuffer(body)) {
      headers['Content-Type'] = 'application/json'
      body = JSON.stringify(body)
    }
    const call = http.request({ host: '127.0.0.1', port: appPort, method, path, agent, headers, timeout: 30_000 }, (response) => {
      const chunks = []
      response.on('data', (chunk) => chunks.push(chunk))
      response.on('end', () => resolve({ status: response.statusCode, body: Buffer.concat(chunks) }))
      response.on('error', reject)
    })
    call.on('timeout', () => call.destroy(new Error('timeout')))
    call.on('error', reject)
    call.end(body)
  })
}

const people = { citizen: 'load-citizen@load.invalid', admin: 'load-admin@load.invalid', superAdmin: 'load-super@load.invalid' }

async function up(issues = 1_000_000) {
  if (existsSync(stateFile)) throw new Error('Already up. Run "node loadtest/run.mjs down" first.')
  mkdirSync(work, { recursive: true })
  const secret = () => randomBytes(24).toString('hex')
  const state = { dbPassword: secret(), jwtSecret: secret(), userPassword: secret() }
  saveState(state)
  execFileSync('docker', ['run', '-d', '--name', container, '-p', `127.0.0.1:${dbPort}:5432`,
    '-e', 'POSTGRES_USER=load', '-e', 'POSTGRES_DB=civicfix_load', '-e', 'POSTGRES_PASSWORD', 'postgis/postgis:18-3.7'],
  { env: { ...process.env, POSTGRES_PASSWORD: state.dbPassword } })
  await waitFor('The database', () => execFileSync('docker', ['exec', container, 'pg_isready', '-h', '127.0.0.1', '-U', 'load'], { stdio: 'pipe' }), 60)

  await startApp(state) // creates the tables
  for (const [name, email] of Object.entries(people)) {
    await request('POST', '/api/v1/auth/register', { body: { fullName: name, email, password: state.userPassword } })
  }
  sql(`update app_user set role = 'DEPT_ADMIN', department_id = (select id from department where name = 'Sanitation') where email = '${people.admin}';
       update app_user set role = 'SUPER_ADMIN' where email = '${people.superAdmin}'`)
  await stopApp(state)

  console.log(`Writing ${Number(issues).toLocaleString('en')} issues…`)
  sql(readFileSync(join(here, 'seed.sql'), 'utf8'), '-v', `issues=${Number(issues)}`)
  sql('vacuum analyze')
  // On its first start the app scores all open issues and escalates the overdue ones. Let that finish.
  await startApp(state)
  await waitFor('The background work', () => sql(`
    select not exists (select 1 from civic_issue where status in ('REPORTED','UNDER_REVIEW','ASSIGNED','IN_PROGRESS') and priority_score = 0)
       and not exists (select 1 from civic_issue i join category c on c.id = i.category_id
         where i.status in ('REPORTED','UNDER_REVIEW','ASSIGNED','IN_PROGRESS') and i.due_at + make_interval(hours => c.sla_hours) < now() - interval '2 minutes'
           and not exists (select 1 from escalation e where e.issue_id = i.id and e.level = 2))`) === 't', 600)
  sql('vacuum analyze')
  console.log(sql(`select status || coalesce(' ' || closure_reason, '') || ': ' || count(*) from civic_issue group by status, closure_reason order by 1`))
  console.log(sql(`select 'reports: ' || count(*) from report`))
}

/** A small random number generator with a fixed start, so that every run sends the same requests. */
function generator(seed) {
  return () => {
    seed = (seed + 0x6d2b79f5) | 0
    let t = Math.imul(seed ^ (seed >>> 15), 1 | seed)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

const screens = [[320, 407], [928, 440]] // the map on a phone and on a PC, in pixels
const unfinished = 'REPORTED,UNDER_REVIEW,ASSIGNED,IN_PROGRESS,RESOLVED'

function mapBox(latitude, longitude, zoom, [width, height]) {
  const degrees = 360 / (256 * 2 ** zoom)
  const [x, y] = [(width * degrees) / 2, (height * degrees * Math.cos((latitude * Math.PI) / 180)) / 2]
  return [longitude - x, latitude - y, longitude + x, latitude + y].map((n) => n.toFixed(5)).join(',')
}

async function scenarios(state) {
  const tokens = {}
  for (const [name, email] of Object.entries(people)) {
    const answer = await request('POST', '/api/v1/auth/login', { body: { email, password: state.userPassword } })
    tokens[name] = JSON.parse(answer.body).accessToken
  }
  // Real places from the data, because people report where problems are.
  const places = sql('select ST_Y(location::geometry), ST_X(location::geometry) from civic_issue where id % 401 = 1 order by id')
    .split('\n').map((line) => line.split('|').map(Number))
  const categories = sql('select id from category order by id').split('\n')
  const openPlaces = sql(`select ST_Y(location::geometry), ST_X(location::geometry) from civic_issue
    where status in ('REPORTED','UNDER_REVIEW','ASSIGNED','IN_PROGRESS') and id % 31 = 1 order by id`)
    .split('\n').map((line) => line.split('|').map(Number))
  const lastIssue = Number(sql('select max(id) from civic_issue'))
  const next = generator(2026)
  const pick = (list) => list[Math.floor(next() * list.length)]
  const near = (spread, from = places) => pick(from).map((degree) => degree + (next() - 0.5) * spread)

  return {
    nearby: () => {
      const [lat, lng] = near(0.0004, openPlaces) // within about 25 m of an open issue, so that there is something to find
      return { path: `/api/v1/issues/nearby?lat=${lat.toFixed(6)}&lng=${lng.toFixed(6)}&categoryId=${pick(categories)}`, token: tokens.citizen }
    },
    'map-opening': () => ({ path: `/api/v1/public/issues?bbox=${mapBox(17.385, 78.4867, 12, pick(screens))}&status=${unfinished}` }),
    'map-all': () => ({ path: `/api/v1/public/issues?bbox=${mapBox(17.385, 78.4867, 12, pick(screens))}` }), // closed ones too
    'map-zoomed': () => ({ path: `/api/v1/public/issues?bbox=${mapBox(...near(0.01), pick([14, 15, 16, 17]), pick(screens))}&status=${unfinished}` }),
    queue: () => ({
      path: `/api/v1/issues?status=${pick(['REPORTED,UNDER_REVIEW', 'REPORTED,UNDER_REVIEW', 'ASSIGNED,IN_PROGRESS'])}&page=${pick([0, 0, 0, 1, 2])}`,
      token: pick([tokens.admin, tokens.superAdmin]),
    }),
    'queue-search': () => ({ path: `/api/v1/issues?q=${encodeURIComponent(`house ${1000 + Math.floor(next() * 9000)}`)}&sort=dueAt,asc`, token: tokens.superAdmin }),
    'queue-all': () => ({ path: `/api/v1/issues?page=${pick([0, 0, 1, 5])}&sort=${pick(['priorityScore,desc', 'createdAt,desc'])}`, token: pick([tokens.admin, tokens.superAdmin]) }),
    dashboard: () => ({ path: '/api/v1/analytics/summary', token: pick([tokens.admin, tokens.superAdmin]) }),
    totals: () => ({ path: '/api/v1/public/totals' }),
    'issue-page': () => ({ path: `/api/v1/public/issues/${1 + Math.floor(next() * lastIssue)}`, allowed: [404] }), // Rejected ones are not public.
    'my-reports': () => ({ path: '/api/v1/reports/mine', token: citizenToken(state, 1 + Math.floor(next() * 20_000)) }),
    /** Like the app: look for the same problem nearby, then send, naming what was shown. */
    report: async () => {
      // Not repeatable like the rest: the same people reporting again would reach their daily limit.
      const [lat, lng] = pick(places).map((degree) => degree + (Math.random() - 0.5) * 0.01)
      const token = citizenToken(state, 1 + Math.floor(Math.random() * 20_000))
      const categoryId = pick(categories)
      const found = await request('GET', `/api/v1/issues/nearby?lat=${lat}&lng=${lng}&categoryId=${categoryId}`, { token })
      const fields = [['categoryId', categoryId], ['latitude', lat], ['longitude', lng], ['gpsAccuracyM', 12], ['description', 'Sent by the load test, with a photo.'],
        ...JSON.parse(found.body).sameCategory.map((issue) => ['seenIssueIds', issue.id])]
      const line = `load-${randomUUID()}`
      const head = fields.map(([name, value]) => `--${line}\r\nContent-Disposition: form-data; name="${name}"\r\n\r\n${value}\r\n`).join('')
        + `--${line}\r\nContent-Disposition: form-data; name="photos"; filename="a.jpg"\r\nContent-Type: image/jpeg\r\n\r\n`
      return {
        method: 'POST', path: '/api/v1/reports', token,
        body: Buffer.concat([Buffer.from(head), photo, Buffer.from(`\r\n--${line}--\r\n`)]),
        headers: { 'Content-Type': `multipart/form-data; boundary=${line}`, 'Idempotency-Key': randomUUID() },
        allowed: [409], // Someone else reported the same thing in between. The app would ask again.
      }
    },
  }
}

const percentile = (sorted, p) => sorted[Math.max(0, Math.ceil(sorted.length * p) - 1)]
const ms = (value) => Number(value.toFixed(1))

const photo = readFileSync(join(here, 'photo.jpg'))

/** The seeded citizens have no password, so the test signs their tokens itself. It knows its own secret. */
function citizenToken({ jwtSecret }, number) {
  const part = (value) => Buffer.from(JSON.stringify(value)).toString('base64url')
  const now = Math.floor(Date.now() / 1000)
  const text = `${part({ alg: 'HS256' })}.${part({ iss: 'civicfix', sub: String(1_000_000 + number), iat: now, exp: now + 600, role: 'CITIZEN', ver: 0 })}`
  return `${text}.${createHmac('sha256', jwtSecret).update(text).digest('base64url')}`
}

async function run(next, durationMs) {
  const times = []
  const errors = {}
  let bytes = 0
  const start = performance.now()
  await Promise.all(Array.from({ length: users }, async () => {
    while (performance.now() - start < durationMs) {
      const { method = 'GET', path, allowed = [], ...options } = await next()
      const sent = performance.now()
      try {
        const answer = await request(method, path, options)
        bytes += answer.body.length
        if (answer.status >= 300 && !allowed.includes(answer.status)) errors[answer.status] = (errors[answer.status] ?? 0) + 1
      } catch (error) {
        errors[error.message] = (errors[error.message] ?? 0) + 1
      }
      times.push(performance.now() - sent) // failed requests count too
    }
  }))
  return { times, errors, bytes, seconds: (performance.now() - start) / 1000 }
}

async function measure(names, results = {}, suffix = '') {
  const all = await scenarios(loadState())
  names = names.length ? names : Object.keys(all)
  // Java gets faster while it runs, so nothing is measured until every request has run for a while.
  for (const name of names) await run(all[name], warmUpMs)
  for (const name of names) {
    const parts = []
    for (let i = 0; i < rounds; i++) parts.push(await run(all[name], roundMs))
    const times = parts.flatMap((part) => part.times).sort((a, b) => a - b)
    const failed = parts.flatMap((part) => Object.values(part.errors)).reduce((a, b) => a + b, 0)
    results[name + suffix] = {
      requests: times.length,
      perSecond: ms(times.length / parts.reduce((sum, part) => sum + part.seconds, 0)),
      p50: ms(percentile(times, 0.5)), p95: ms(percentile(times, 0.95)), p99: ms(percentile(times, 0.99)),
      p95ByRound: parts.map((part) => ms(percentile(part.times.sort((a, b) => a - b), 0.95))),
      errors: failed, errorKinds: parts.flatMap((part) => Object.entries(part.errors)).reduce((sum, [kind, n]) => ({ ...sum, [kind]: (sum[kind] ?? 0) + n }), {}),
      averageKb: ms(parts.reduce((sum, part) => sum + part.bytes, 0) / times.length / 1024),
    }
    console.log(name + suffix, JSON.stringify(results[name + suffix]))
  }
  return results
}

function save(label, results) {
  mkdirSync(join(here, 'results'), { recursive: true })
  writeFileSync(join(here, 'results', `${label}.json`), JSON.stringify({ users, warmUpMs, rounds, roundMs, results }, null, 2) + '\n')
}

// What people do at the same time, in shares of 100. Every tenth request is a new report with a photo.
const mix = { 'map-zoomed': 30, 'map-opening': 10, nearby: 15, 'issue-page': 15, 'my-reports': 10, queue: 8, dashboard: 2, report: 10 }

/** Browsing and reporting together, with more and more people. Nobody pauses, so this is harder than real life. */
async function crowd() {
  const all = await scenarios(loadState())
  const next = generator(7)
  const results = {}
  for (const people of crowds) {
    const times = {}
    const errors = {}
    const session = async (until, measured) => {
      while (performance.now() < until) {
        let share = next() * 100
        const name = Object.keys(mix).find((key) => (share -= mix[key]) < 0)
        let sent = performance.now()
        try {
          const { method = 'GET', path, allowed = [], ...options } = await all[name]()
          sent = performance.now()
          const { status } = await request(method, path, options)
          if (measured && status >= 300 && !allowed.includes(status)) errors[`${name} ${status}`] = (errors[`${name} ${status}`] ?? 0) + 1
        } catch (error) {
          if (measured) errors[`${name} ${error.message}`] = (errors[`${name} ${error.message}`] ?? 0) + 1
        }
        if (measured) (times[name] ??= []).push(performance.now() - sent)
      }
    }
    const everyone = (durationMs, measured) => Promise.all(Array.from({ length: people }, () => session(performance.now() + durationMs, measured)))
    await everyone(warmUpMs, false)
    const start = performance.now()
    await everyone(crowdMs, true)
    const seconds = (performance.now() - start) / 1000
    const facts = (list) => {
      list.sort((a, b) => a - b)
      return { requests: list.length, p50: ms(percentile(list, 0.5)), p95: ms(percentile(list, 0.95)), p99: ms(percentile(list, 0.99)) }
    }
    const everything = facts(Object.values(times).flat())
    results[`${people} users`] = {
      all: { ...everything, perSecond: ms(everything.requests / seconds) }, errors,
      ...Object.fromEntries(Object.keys(mix).filter((name) => times[name]).map((name) => [name, facts(times[name])])),
    }
    console.log(`${people} users`, JSON.stringify(results[`${people} users`], null, 1).replace(/\n\s{2,}/g, ' '))
  }
  return results
}

const index = 'create index ix_issue_location on civic_issue using gist (location)'

/** One right after the other, so that both meet the laptop in the same state. */
async function compareIndex() {
  const results = await measure(['nearby'])
  sql('drop index ix_issue_location; analyze civic_issue')
  try {
    return await measure(['nearby'], results, '-without-index')
  } finally {
    sql(`${index}; analyze civic_issue`)
  }
}

/** The query behind the nearby search, as in CivicIssueRepository.findOpenNear, at the busiest place. */
function explain() {
  const [lat, lng, category] = sql(`select ST_Y(location::geometry), ST_X(location::geometry), category_id from civic_issue
    where status = 'REPORTED' order by id limit 1`).split('|')
  const point = `ST_SetSRID(ST_MakePoint(${lng}, ${lat}), 4326)::geography`
  const query = `explain (analyze, buffers) select i.id, ST_Distance(i.location, ${point}) as distance_m
    from civic_issue i join category c on c.id = i.category_id
    where i.status in ('REPORTED','UNDER_REVIEW','ASSIGNED','IN_PROGRESS') and i.category_id = ${category}
      and ST_DWithin(i.location, ${point}, c.duplicate_radius_m) order by distance_m, i.id limit 20;`
  // Each is run twice, so that the second one finds its data in memory. The index comes back by itself.
  const text = `With the spatial index\n\n${sql(query + query).split('\n').slice(-30).join('\n')}\n\nWithout it\n\n`
    + sql(`begin; drop index ix_issue_location; ${query} ${query} rollback;`)
  mkdirSync(join(here, 'results'), { recursive: true })
  writeFileSync(join(here, 'results', 'explain-nearby.txt'), text + '\n')
  console.log(text)
}

async function down() {
  if (existsSync(stateFile)) await stopApp(loadState())
  execFileSync('docker', ['rm', '-f', '-v', container], { stdio: 'inherit' })
  rmSync(work, { recursive: true, force: true })
}

const [command, label = 'latest', ...only] = process.argv.slice(2)
const commands = {
  up: () => up(process.argv[3]),
  measure: async () => save(label, await measure(only)),
  crowd: async () => save(label, await crowd()),
  'compare-index': async () => save(label, await compareIndex()),
  explain,
  restart: async () => {
    const state = loadState()
    await stopApp(state)
    await startApp(state)
    const start = performance.now()
    await waitUntilQuiet()
    console.log(`Background work took ${Math.round((performance.now() - start) / 1000)} s`)
    // A new Java process compiles its busiest code while it runs, which takes far longer than one warm-up.
    for (const next of Object.values(await scenarios(loadState()))) await run(next, 5_000)
  },
  down,
}
if (!commands[command]) {
  console.error(`Use one of: ${Object.keys(commands).join(', ')}`)
  process.exit(1)
}
await commands[command]()
agent.destroy()
