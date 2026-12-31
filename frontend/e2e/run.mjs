// Starts CivicFix with demo data in containers of its own, runs the browser tests and removes it all again.
// It shares nothing with a CivicFix that is already running, not even the port.
import { spawnSync } from 'node:child_process'
import { join } from 'node:path'

const root = join(import.meta.dirname, '..', '..')
const port = '8090'
const docker = (args, options = {}) => spawnSync('docker',
  ['compose', '-p', 'civicfix-e2e', '-f', 'compose.yaml', '-f', 'compose.demo.yaml', ...args],
  { cwd: root, stdio: 'inherit', env: { ...process.env, CIVICFIX_PORT: port, FIRST_ADMIN_EMAIL: '' }, ...options })

let status = 1
try {
  if (docker(['up', '--build', '--detach', '--wait']).status === 0) {
    const password = docker(['exec', '-T', 'backend', 'cat', '/secrets/DEMO_PASSWORD'], { stdio: 'pipe', encoding: 'utf8' }).stdout
    status = spawnSync(process.execPath, [join('node_modules', '@playwright', 'test', 'cli.js'), 'test', ...process.argv.slice(2)], {
      cwd: join(root, 'frontend'), stdio: 'inherit',
      env: { ...process.env, BASE_URL: `http://localhost:${port}`, DEMO_PASSWORD: password },
    }).status ?? 1
  }
  if (status !== 0) docker(['logs', '--tail', '60', 'backend', 'web'])
} finally {
  docker(['down', '--volumes'])
}
process.exit(status)
