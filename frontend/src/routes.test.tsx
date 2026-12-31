import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { StrictMode } from 'react'
import { MemoryRouter } from 'react-router'
import { expect, test } from 'vitest'
import { SessionProvider } from './auth/SessionProvider'
import { ToastProvider } from './components/ToastProvider'
import { AppRoutes } from './routes'
import { fakeServer, sessionFor } from './test/fakeServer'

function open(path: string) {
  render(
    <StrictMode>
      <MemoryRouter initialEntries={[path]}>
        <SessionProvider>
          <ToastProvider>
            <AppRoutes />
          </ToastProvider>
        </SessionProvider>
      </MemoryRouter>
    </StrictMode>,
  )
}

const noCookie = () => ({ status: 401 })
const signedIn = () => ({ status: 200, data: sessionFor('t') })
const reports = (...items: object[]) => () => ({ status: 200, data: { items, page: 0, size: 20, totalItems: items.length, totalPages: 1 } })

test('home sends a signed-out visitor to sign in', async () => {
  fakeServer({ '/refresh': noCookie })
  open('/')
  expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument()
})

test('a page load restores the session with a single refresh', async () => {
  const calls = fakeServer({ '/refresh': () => ({ status: 200, data: sessionFor('t') }) })
  open('/')
  expect(await screen.findByRole('heading', { name: 'Hello, Asha' })).toBeInTheDocument()
  // StrictMode runs effects twice; a second refresh would look like token theft.
  expect(calls.filter((path) => path === '/refresh')).toHaveLength(1)
})

test('registering signs the new citizen in, and signing out returns to sign in', async () => {
  fakeServer({
    '/refresh': noCookie,
    '/register': () => ({ status: 201 }),
    '/login': () => ({ status: 200, data: sessionFor('t') }),
    '/logout': () => ({ status: 204 }),
    '/reports/mine': reports(),
  })
  open('/register')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Full name'), 'Asha')
  await user.type(screen.getByLabelText('Email'), 'asha@example.com')
  await user.type(screen.getByLabelText('Password'), 'correct horse')
  await user.click(screen.getByRole('button', { name: 'Create account' }))
  expect(await screen.findByRole('heading', { name: 'Hello, Asha' })).toBeInTheDocument()

  expect(screen.getByText('Your account is ready.')).toBeInTheDocument()
  await user.click(screen.getAllByRole('link', { name: 'Account' })[0])
  await user.click(screen.getByRole('button', { name: 'Sign out' }))
  expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument()
})

test('field errors from the server appear next to the field', async () => {
  fakeServer({
    '/refresh': noCookie,
    '/register': () => ({
      status: 400,
      data: { detail: 'Some fields are not valid.', errors: { email: 'Enter a valid email.' } },
    }),
  })
  open('/register')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Full name'), 'Asha')
  await user.type(screen.getByLabelText('Email'), 'a@b')
  await user.type(screen.getByLabelText('Password'), 'correct horse')
  await user.click(screen.getByRole('button', { name: 'Create account' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Some fields are not valid.')
  expect(screen.getByLabelText('Email')).toHaveAccessibleDescription('Enter a valid email.')
})

test('a failed sign-in shows the reason', async () => {
  fakeServer({
    '/refresh': noCookie,
    '/login': () => ({ status: 401, data: { detail: 'Email or password is incorrect.' } }),
  })
  open('/login')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Email'), 'asha@example.com')
  await user.type(screen.getByLabelText('Password'), 'wrong password')
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Email or password is incorrect.')
})

test('home explains itself when there are no reports', async () => {
  fakeServer({ '/refresh': signedIn, '/reports/mine': reports() })
  open('/')
  expect(await screen.findByRole('heading', { name: 'You have not reported anything yet' })).toBeInTheDocument()
  for (const link of screen.getAllByRole('link', { name: /report/i })) expect(link).toHaveAttribute('href', '/report')
})

test('home lists reports, and an unverified closure does not read as verified', async () => {
  const report = { id: 1, issueId: 1, category: 'Water leak', description: 'Leaking pipe', createdAt: '2026-12-30T10:00:00Z', photoIds: [] }
  fakeServer({
    '/refresh': signedIn,
    '/reports/mine': reports(
      { ...report, status: 'IN_PROGRESS', closureReason: null },
      { ...report, id: 2, status: 'CLOSED', closureReason: 'UNVERIFIED' },
    ),
  })
  open('/')
  expect(await screen.findByText('In progress')).toBeInTheDocument()
  expect(screen.getByText('Closed, not verified')).toBeInTheDocument()
})

test('home offers a retry when reports fail to load', async () => {
  let working = false
  fakeServer({ '/refresh': signedIn, '/reports/mine': () => (working ? reports()() : { status: 500 }) })
  open('/')
  const retry = await screen.findByRole('button', { name: 'Try again' })
  working = true
  await userEvent.setup().click(retry)
  expect(await screen.findByRole('heading', { name: 'You have not reported anything yet' })).toBeInTheDocument()
})

test('older reports load on request', async () => {
  const report = { issueId: 1, category: 'Water leak', status: 'REPORTED', closureReason: null, createdAt: '2026-12-30T10:00:00Z', photoIds: [] }
  fakeServer({
    '/refresh': signedIn,
    '/reports/mine': (config) => {
      const page = (config.params as { page: number }).page
      return { status: 200, data: { items: [{ ...report, id: page + 1, description: `From page ${page}` }], page, size: 10, totalItems: 2, totalPages: 2 } }
    },
  })
  open('/')
  await userEvent.setup().click(await screen.findByRole('button', { name: 'Show older reports' }))
  expect(await screen.findByText('From page 1')).toBeInTheDocument()
  expect(screen.getByText('From page 0')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Show older reports' })).not.toBeInTheDocument()
})

const mapIssue = { id: 1, category: 'Water leak', status: 'CLOSED', closureReason: 'UNVERIFIED', latitude: 17.4, longitude: 78.5, reportedAt: '2026-12-30T10:00:00Z', photos: [{ id: 40, afterRepair: true }] }

test('the map is public and lists what its pins show', async () => {
  const queries: { status?: string; category?: string }[] = []
  fakeServer({
    '/refresh': noCookie,
    '/categories': () => ({ status: 200, data: [{ id: 7, name: 'Water leak' }] }),
    '/public/issues': (config) => {
      queries.push(config.params as object)
      return { status: 200, data: { total: 1, items: [mapIssue], groups: [] } }
    },
  })
  open('/map')
  expect(await screen.findByText('Closed, not verified', undefined, { timeout: 5000 })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Sign in' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: /After photo of Water leak/ })).toHaveAttribute('href', '/api/v1/public/photos/40')
  expect(queries[0].status).not.toContain('CLOSED')

  const user = userEvent.setup()
  await user.selectOptions(screen.getByLabelText('Status'), 'Closed')
  await user.selectOptions(screen.getByLabelText('Category'), 'Water leak')
  await waitFor(() => expect(queries.at(-1)).toMatchObject({ status: 'CLOSED', category: '7' }))
})

test('an empty part of the map says so', async () => {
  fakeServer({ '/refresh': signedIn, '/public/issues': () => ({ status: 200, data: { total: 0, items: [], groups: [] } }) })
  open('/map')
  expect(await screen.findByRole('heading', { name: 'Nothing to show here' }, { timeout: 5000 })).toBeInTheDocument()
  expect(screen.getAllByRole('link', { name: 'Home' }).length).toBeGreaterThan(0)
})

test('a crowded map shows counts instead of a part of the pins', async () => {
  fakeServer({ '/refresh': noCookie, '/public/issues': () => ({ status: 200, data: { total: 12345, items: [mapIssue], groups: [{ count: 12345, latitude: 17.4, longitude: 78.5 }] } }) })
  open('/map')
  expect(await screen.findByText(/12,345 problems\. The numbers on the map show where/, {}, { timeout: 5000 })).toBeInTheDocument()
  expect(screen.getByTitle('12,345 problems here. Zoom in.')).toHaveTextContent('12k')
})
