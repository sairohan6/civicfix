import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { InternalAxiosRequestConfig } from 'axios'
import { MemoryRouter } from 'react-router'
import { expect, test } from 'vitest'
import type { Role } from '../../api/client'
import { SessionProvider } from '../../auth/SessionProvider'
import { ToastProvider } from '../../components/ToastProvider'
import { AppRoutes } from '../../routes'
import { fakeServer, sessionFor } from '../../test/fakeServer'

type Handler = (config: InternalAxiosRequestConfig) => { status: number; data?: unknown }
const ok = (data: unknown) => () => ({ status: 200, data })

function open(path: string, role: Role, handlers: Record<string, Handler>) {
  const session = sessionFor('t')
  session.user = { ...session.user, role, departmentId: role === 'DEPT_ADMIN' ? 1 : null }
  fakeServer({
    '/refresh': ok(session),
    '/admin/departments': ok([{ id: 1, name: 'Roads' }, { id: 2, name: 'Water' }]),
    '/reports/mine': ok({ items: [], page: 0, size: 10, totalItems: 0, totalPages: 0 }),
    ...handlers,
  })
  render(
    <MemoryRouter initialEntries={[path]}>
      <SessionProvider><ToastProvider><AppRoutes /></ToastProvider></SessionProvider>
    </MemoryRouter>,
  )
  return userEvent.setup()
}

const issue = {
  id: 5, version: 3, category: 'Pothole', departmentId: 1, status: 'UNDER_REVIEW', closureReason: null, severity: 2,
  latitude: 17.4, longitude: 78.5, createdAt: '2026-12-30T10:00:00Z', dueAt: '2027-01-02T10:00:00Z', overdue: false, mergedIntoId: null,
}
const details = (change: object = {}, issueChange: object = {}) => ({
  issue: { ...issue, ...issueChange },
  actions: ['REVIEW', 'REJECT', 'ASSIGN', 'MERGE'],
  worker: null,
  reporters: 1,
  reports: [{ id: 9, description: 'Deep hole', createdAt: '2026-12-30T10:00:00Z', photos: [{ id: 31, approved: false }] }],
  timeline: [{ from: null, to: 'REPORTED', note: null, at: '2026-12-30T10:00:00Z' }],
  mergeTargets: [{ id: 6, category: 'Water leak', status: 'REPORTED', distanceM: 7, createdAt: '2026-12-29T10:00:00Z', reporters: 2 }],
  workers: [{ id: 21, fullName: 'Ravi', activeTasks: 1 }],
  ...change,
})
const body = (config: InternalAxiosRequestConfig) => JSON.parse(config.data as string) as unknown
const loaded = () => screen.findByRole('heading', { name: 'Pothole #5' }, { timeout: 5000 })

test.each(['CITIZEN', 'WORKER'] as const)('a %s has no admin pages', async (role) => {
  open('/admin', role, {})
  expect(await screen.findByRole('heading', { name: 'Hello, Asha' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Queue' })).not.toBeInTheDocument()
})

test('the queue starts with what needs a decision and marks overdue issues', async () => {
  const queries: unknown[] = []
  const user = open('/admin', 'DEPT_ADMIN', {
    '/issues': (config) => {
      queries.push(config.params)
      const items = [{ issue: { ...issue, overdue: true }, reporters: 2, worker: null }]
      return { status: 200, data: { items, page: 0, size: 20, totalItems: 1, totalPages: 1 } }
    },
  })
  expect(await screen.findByRole('link', { name: 'Pothole #5' })).toHaveAttribute('href', '/admin/issues/5')
  expect(screen.getByText(/Overdue since/)).toBeInTheDocument()
  expect(queries[0]).toMatchObject({ status: 'REPORTED,UNDER_REVIEW', page: 0 })
  expect(screen.queryByLabelText('Department')).not.toBeInTheDocument()
  await user.selectOptions(screen.getByLabelText('Show'), 'With a worker')
  await waitFor(() => expect(queries.at(-1)).toMatchObject({ status: 'ASSIGNED,IN_PROGRESS' }))
})

test('a review sends the severity, the approved photos and the version seen', async () => {
  const sent: unknown[] = []
  const user = open('/admin/issues/5', 'DEPT_ADMIN', {
    '/issues/5': ok(details()),
    '/issues/5/review': (config) => (sent.push(body(config)), { status: 204 }),
  })
  await loaded()
  await user.click(screen.getByRole('checkbox', { name: 'Approve' }))
  await user.selectOptions(screen.getByLabelText('How serious is it?'), '3, serious')
  await user.click(screen.getByRole('button', { name: 'Save changes' }))
  expect(await screen.findByText('The review was saved.')).toBeInTheDocument()
  expect(sent).toEqual([{ version: 3, severity: 3, approvedPhotoIds: [31] }])
})

test('assign, merge and reject send what was chosen', async () => {
  const sent: Record<string, unknown> = {}
  const record = (name: string): Handler => (config) => ((sent[name] = body(config)), { status: 204 })
  const user = open('/admin/issues/5', 'DEPT_ADMIN', {
    '/issues/5': ok(details()),
    '/issues/5/assign': record('assign'),
    '/issues/5/merge': record('merge'),
    '/issues/5/reject': record('reject'),
  })
  await loaded()
  await user.selectOptions(screen.getByLabelText('Worker'), 'Ravi (1 task)')
  await user.click(screen.getByRole('button', { name: 'Assign' }))
  await screen.findByText('The worker was assigned.')
  await user.click(screen.getByRole('radio', { name: /Water leak #6.*7 m away.*2 people/ }))
  await user.click(screen.getByRole('button', { name: 'Merge into #6' }))
  await screen.findByText('The issues were merged.')
  await user.type(screen.getByLabelText('Reason'), 'Private road')
  await user.click(screen.getByRole('button', { name: 'Reject' }))
  await screen.findByText('The issue was rejected.')
  expect(sent).toEqual({
    assign: { version: 3, workerId: 21 }, merge: { version: 3, targetIssueId: 6 }, reject: { version: 3, reason: 'Private road' },
  })
})

test('after a conflict the page explains it and loads the current state', async () => {
  let changed = false
  const user = open('/admin/issues/5', 'DEPT_ADMIN', {
    '/issues/5': () => ({
      status: 200,
      data: changed ? details({ actions: [], reports: [] }, { version: 4, status: 'CLOSED', closureReason: 'MERGED', mergedIntoId: 6 }) : details(),
    }),
    '/issues/5/reject': () => {
      changed = true
      return { status: 409, data: { detail: 'Someone else changed this issue.' } }
    },
  })
  await loaded()
  await user.type(screen.getByLabelText('Reason'), 'Private road')
  await user.click(screen.getByRole('button', { name: 'Reject' }))
  expect(await screen.findByText('Someone else changed this issue.')).toBeInTheDocument()
  expect(await screen.findByRole('link', { name: 'issue #6' })).toHaveAttribute('href', '/admin/issues/6')
  expect(screen.queryByRole('button', { name: 'Reject' })).not.toBeInTheDocument()
})

test('a missing choice is explained at its field', async () => {
  const user = open('/admin/issues/5', 'DEPT_ADMIN', {
    '/issues/5': ok(details()),
    '/issues/5/assign': () => ({ status: 400, data: { detail: 'Some fields are not valid.', errors: { workerId: 'Choose a worker.' } } }),
  })
  await loaded()
  await user.click(screen.getByRole('button', { name: 'Assign' }))
  await waitFor(() => expect(screen.getByLabelText('Worker')).toBeInvalid())
  expect(screen.getByLabelText('Worker')).toHaveAccessibleDescription(/Choose a worker/)
})

const staff = [
  { id: 1, fullName: 'Asha', email: 'asha@example.com', role: 'DEPT_ADMIN', departmentId: 1, activeTasks: 0 },
  { id: 21, fullName: 'Ravi', email: 'ravi@example.com', role: 'WORKER', departmentId: 1, activeTasks: 1 },
]

test('a department admin can only add workers to their own department', async () => {
  const sent: unknown[] = []
  const user = open('/admin/staff', 'DEPT_ADMIN', {
    '/admin/users': ok(staff),
    '/admin/users/role': (config) => (sent.push(body(config)), { status: 204 }),
  })
  await user.type(await screen.findByLabelText('Email'), 'meena@example.com')
  expect(screen.queryByLabelText('Role')).not.toBeInTheDocument()
  expect(screen.getAllByRole('button', { name: /Remove role/ })).toHaveLength(1)
  await user.click(screen.getByRole('button', { name: 'Add worker' }))
  await screen.findByText('The role was given.')
  expect(sent).toEqual([{ email: 'meena@example.com', role: 'WORKER', departmentId: 1 }])
})

test('a super admin chooses the role and department, and errors stay at their field', async () => {
  const user = open('/admin/staff', 'SUPER_ADMIN', {
    '/admin/users': ok(staff),
    '/admin/users/role': () => ({ status: 400, data: { detail: 'x', errors: { email: 'No account uses this email.' } } }),
  })
  await user.type(await screen.findByLabelText('Email'), 'nobody@example.com')
  await user.selectOptions(screen.getByLabelText('Role'), 'Department admin')
  await user.selectOptions(screen.getByLabelText('Department'), 'Water')
  await user.click(screen.getByRole('button', { name: 'Give role' }))
  expect(await screen.findByText('No account uses this email.')).toBeInTheDocument()
  expect(screen.getByLabelText('Email')).toHaveValue('nobody@example.com')
  expect(screen.getAllByRole('button', { name: /Remove role/ })).toHaveLength(2)
})

test('a citizen opens the history of a report and reads why it was rejected', async () => {
  const report = { id: 9, issueId: 5, category: 'Pothole', description: 'Deep hole', status: 'REJECTED', closureReason: null, createdAt: '2026-12-30T10:00:00Z', photoIds: [] }
  const user = open('/', 'CITIZEN', {
    '/reports/mine': ok({ items: [report], page: 0, size: 10, totalItems: 1, totalPages: 1 }),
    '/issues/5/timeline': ok([
      { from: null, to: 'REPORTED', note: null, at: '2026-12-30T10:00:00Z' },
      { from: 'UNDER_REVIEW', to: 'REJECTED', note: 'This is a private road.', at: '2026-12-30T12:00:00Z' },
    ]),
  })
  await user.click(await screen.findByRole('button', { name: /What has happened/ }))
  expect(await screen.findByText('This is a private road.')).toBeInTheDocument()
})
