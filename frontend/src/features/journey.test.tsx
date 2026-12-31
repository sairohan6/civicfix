import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { InternalAxiosRequestConfig } from 'axios'
import { MemoryRouter } from 'react-router'
import { expect, test } from 'vitest'
import type { Role } from '../api/client'
import { SessionProvider } from '../auth/SessionProvider'
import { ToastProvider } from '../components/ToastProvider'
import { AppRoutes } from '../routes'
import { fakeServer, sessionFor } from '../test/fakeServer'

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
  latitude: 17.4, longitude: 78.5, createdAt: '2026-12-30T10:00:00Z', dueAt: '2027-01-02T10:00:00Z', overdue: false, mergedIntoId: null, resolutionRound: 0, reopenCount: 0,
  priority: {
    score: 64.08,
    parts: [
      { signal: 'SEVERITY', points: 23.33, max: 35 }, { signal: 'SAFETY', points: 20, max: 25 },
      { signal: 'REPORTERS', points: 10.74, max: 20 }, { signal: 'AGE', points: 10, max: 20 },
    ],
  },
}
const details = (change: object = {}, issueChange: object = {}) => ({
  issue: { ...issue, ...issueChange },
  actions: ['REVIEW', 'REJECT', 'ASSIGN', 'MERGE', 'TRANSFER'],
  worker: null,
  reporters: 1,
  reports: [{ id: 9, description: 'Deep hole', createdAt: '2026-12-30T10:00:00Z', photos: [{ id: 31, approved: false }] }],
  timeline: [{ from: null, to: 'REPORTED', note: null, at: '2026-12-30T10:00:00Z' }],
  mergeTargets: [{ id: 6, category: 'Water leak', status: 'REPORTED', distanceM: 7, createdAt: '2026-12-29T10:00:00Z', reporters: 2 }],
  workers: [{ id: 21, fullName: 'Ravi', activeTasks: 1 }],
  afterPhotos: [],
  votes: null,
  disputes: [],
  mayBeFailedFixOf: [],
  newReportsNearby: [],
  escalations: [],
  repairLocation: null,
  ...change,
})
const body = (config: InternalAxiosRequestConfig) => JSON.parse(config.data as string) as unknown
const loaded = () => screen.findByRole('heading', { name: 'Pothole #5' }, { timeout: 5000 })

test.each(['CITIZEN', 'WORKER'] as const)('a %s has no admin pages', async (role) => {
  open('/admin', role, {})
  expect(await screen.findByRole('heading', { name: 'This page is for admins' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Queue' })).not.toBeInTheDocument()
})

test('a very long queue does not pretend to know its exact length', async () => {
  const items = [{ issue, reporters: 2, worker: null, mayBeFailedFixOf: [], newReportsNearby: [], escalationLevel: null, repairLocation: null }]
  open('/admin', 'DEPT_ADMIN', { '/issues': ok({ items, page: 0, size: 20, totalItems: 10_001, totalPages: 501 }) })
  expect(await screen.findByText(/More than 10,000 issues/)).toBeInTheDocument()
})

test('the queue starts with what needs a decision and marks overdue issues', async () => {
  const queries: unknown[] = []
  const user = open('/admin', 'DEPT_ADMIN', {
    '/issues': (config) => {
      queries.push(config.params)
      const items = [{ issue: { ...issue, overdue: true }, reporters: 2, worker: null, mayBeFailedFixOf: [4], newReportsNearby: [], escalationLevel: 2, repairLocation: null }]
      return { status: 200, data: { items, page: 0, size: 20, totalItems: 1, totalPages: 1 } }
    },
  })
  expect(await screen.findByRole('link', { name: 'Pothole #5' })).toHaveAttribute('href', '/admin/issues/5')
  expect(screen.getByText(/Overdue since/)).toBeInTheDocument()
  expect(screen.getByText('Priority 64')).toBeInTheDocument()
  expect(screen.getByText(/Severity 23.3 \+ Safety risk 20.0 \+ People 10.7 \+ Waiting time 10.0/)).toBeInTheDocument()
  expect(screen.getByText(/the super admin was told/)).toBeInTheDocument()
  expect(screen.getByText(/A repair may have failed/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'issue #4' })).toHaveAttribute('href', '/admin/issues/4')
  expect(queries[0]).toMatchObject({ status: 'REPORTED,UNDER_REVIEW', page: 0 })
  expect(screen.queryByLabelText('Department')).not.toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'With a worker' }))
  await waitFor(() => expect(queries.at(-1)).toMatchObject({ status: 'ASSIGNED,IN_PROGRESS' }))
  await user.type(screen.getByRole('searchbox', { name: 'Search' }), 'charminar{Enter}')
  await user.selectOptions(screen.getByLabelText('Sort by'), 'Earliest deadline')
  await user.click(screen.getByRole('checkbox', { name: 'Only overdue' }))
  await waitFor(() => expect(queries.at(-1)).toMatchObject({ status: 'ASSIGNED,IN_PROGRESS', q: 'charminar', sort: 'dueAt,asc', overdue: true }))
})

test('a review sends the severity, the approved photos and the version seen', async () => {
  const sent: unknown[] = []
  const user = open('/admin/issues/5', 'DEPT_ADMIN', {
    '/issues/5': ok(details()),
    '/issues/5/review': (config) => (sent.push(body(config)), { status: 204 }),
  })
  await loaded()
  await user.click(screen.getByRole('checkbox', { name: /Approve photo 1/ }))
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

test('moving an issue sends the department and the reason', async () => {
  const sent: unknown[] = []
  const user = open('/admin/issues/5', 'DEPT_ADMIN', {
    '/issues/5': ok(details()),
    '/issues/5/transfer': (config) => (sent.push(body(config)), { status: 204 }),
  })
  await loaded()
  await waitFor(() => expect(screen.getByRole('option', { name: 'Water' })).toBeInTheDocument())
  expect(screen.queryByRole('option', { name: 'Roads' })).not.toBeInTheDocument() // Its own department.
  await user.selectOptions(screen.getByLabelText('Department'), 'Water')
  await user.type(screen.getByLabelText('Why?'), 'A burst pipe')
  await user.click(screen.getByRole('button', { name: 'Move' }))
  expect(await screen.findByText('The issue was moved.')).toBeInTheDocument()
  expect(sent).toEqual([{ version: 3, departmentId: 2, reason: 'A burst pipe' }])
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
  { id: 1, fullName: 'Asha', email: 'asha@example.com', role: 'DEPT_ADMIN', departmentId: 1, enabled: true, activeTasks: 0 },
  { id: 21, fullName: 'Ravi', email: 'ravi@example.com', role: 'WORKER', departmentId: 1, enabled: true, activeTasks: 1 },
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

test('a super admin disables an account and enables it again', async () => {
  const sent: unknown[] = []
  let enabled = true
  const user = open('/admin/staff', 'SUPER_ADMIN', {
    '/admin/users': () => ({ status: 200, data: [staff[0], { ...staff[1], enabled }] }),
    '/admin/users/enabled': (config) => {
      sent.push(body(config))
      enabled = !enabled
      return { status: 204 }
    },
  })
  await user.click(await screen.findByRole('button', { name: 'Disable Ravi' }))
  expect(await screen.findByText('Give these tasks to someone else.')).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Enable Ravi' }))
  await screen.findByRole('button', { name: 'Disable Ravi' })
  expect(sent).toEqual([{ email: 'ravi@example.com', enabled: false }, { email: 'ravi@example.com', enabled: true }])
})

test('a super admin adds a department and changes a category', async () => {
  const sent: Record<string, unknown> = {}
  const user = open('/admin/setup', 'SUPER_ADMIN', {
    '/admin/departments': (config) => {
      if (config.method === 'post') sent.department = body(config)
      return { status: 200, data: [{ id: 1, name: 'Roads' }] }
    },
    '/admin/categories': ok([{ id: 7, name: 'Pothole', departmentId: 1, duplicateRadiusM: 20, slaHours: 72, safetyWeight: 0.6 }]),
    '/admin/categories/7': (config) => {
      sent.category = body(config)
      return { status: 400, data: { detail: 'x', errors: { slaHours: 'Use 1 to 8760 hours.' } } }
    },
  })
  await user.click(await screen.findByRole('button', { name: 'Add a department' }, { timeout: 5000 }))
  await user.type(screen.getByLabelText('Name of the department'), 'Parks')
  await user.click(screen.getByRole('button', { name: 'Save' }))
  await screen.findByText('Saved.')
  await user.click(screen.getByRole('button', { name: 'Edit Pothole' }))
  await user.clear(screen.getByLabelText('Hours to repair it'))
  await user.type(screen.getByLabelText('Hours to repair it'), '0')
  await user.click(screen.getByRole('button', { name: 'Save' }))
  expect(await screen.findByText('Use 1 to 8760 hours.')).toBeInTheDocument()
  expect(sent).toEqual({ department: { name: 'Parks' }, category: { name: 'Pothole', departmentId: 1, duplicateRadiusM: 20, slaHours: 0, safetyWeight: 0.6 } })
})

test('only a super admin has the setup page', async () => {
  open('/admin/setup', 'DEPT_ADMIN', {})
  expect(await screen.findByRole('heading', { name: 'This page is for super admins' })).toBeInTheDocument()
})

test('the name and the password can be changed', async () => {
  const sent: unknown[] = []
  const user = open('/account', 'CITIZEN', {
    '/account/name': (config) => (sent.push(body(config)), { status: 200, data: { ...sessionFor('t').user, fullName: 'Asha Rao' } }),
    '/account/password': (config) => {
      sent.push(body(config))
      return sent.length === 2
        ? { status: 400, data: { detail: 'x', errors: { currentPassword: 'This is not your current password.' } } }
        : { status: 200, data: sessionFor('new') }
    },
  })
  const name = await screen.findByLabelText('Full name')
  await user.clear(name)
  await user.type(name, 'Asha Rao')
  await user.click(screen.getByRole('button', { name: 'Save name' }))
  await screen.findByText('Your name was changed.')
  await user.type(screen.getByLabelText('Current password'), 'wrong')
  await user.type(screen.getByLabelText('New password'), 'a new password')
  await user.click(screen.getByRole('button', { name: 'Change password' }))
  expect(await screen.findByText('This is not your current password.')).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Change password' }))
  expect(await screen.findByText(/Your other devices are signed out/)).toBeInTheDocument()
  expect(screen.getByLabelText('Current password')).toHaveValue('')
  expect(sent).toEqual([{ fullName: 'Asha Rao' }, ...Array<object>(2).fill({ currentPassword: 'wrong', newPassword: 'a new password' })])
})

test('a citizen opens the history of a report and reads why it was rejected', async () => {
  const report = { ...repaired, status: 'REJECTED' }
  open('/issues/5', 'CITIZEN', {
    '/reports/mine/5': ok([report]),
    '/issues/5/timeline': ok([
      { from: null, to: 'REPORTED', note: null, at: '2026-12-30T10:00:00Z' },
      { from: 'UNDER_REVIEW', to: 'REJECTED', note: 'This is a private road.', at: '2026-12-30T12:00:00Z' },
    ]),
  })
  // A rejected issue is not public any more, but its reporter still finds it.
  expect(await screen.findByText('This is a private road.', {}, { timeout: 5000 })).toBeInTheDocument()
  expect(screen.getByText('Deep hole')).toBeInTheDocument()
})

test('a repair shows its votes and new reports, and its photos can still be approved', async () => {
  const sent: unknown[] = []
  const user = open('/admin/issues/5', 'DEPT_ADMIN', {
    '/issues/5': ok(details({
      actions: [], afterPhotos: [{ id: 40, approved: false }], newReportsNearby: [12],
      votes: { confirmed: 1, voters: 3, closesAt: '2027-01-07T10:00:00Z' },
      escalations: [{ level: 1, reason: 'OVERDUE', at: '2027-01-02T10:01:00Z' }],
      repairLocation: { distanceM: 2400, accuracyM: 10, far: true },
    }, { status: 'RESOLVED', resolutionRound: 1, priority: null })),
    '/issues/5/photos': (config) => (sent.push(body(config)), { status: 204 }),
  })
  await loaded()
  expect(screen.getByText(/1 of 3 people have confirmed it/)).toBeInTheDocument()
  expect(screen.getByText(/added about 2.4 km from the issue/)).toBeInTheDocument()
  expect(screen.getByText(/the department admin was told/)).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: /^Priority/ })).not.toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'issue #12' })).toBeInTheDocument()
  await user.click(screen.getByRole('checkbox', { name: /photo 1 of the repair/ }))
  await user.click(screen.getByRole('button', { name: 'Save approvals' }))
  expect(await screen.findByText('The approvals were saved.')).toBeInTheDocument()
  expect(sent).toEqual([{ version: 3, approvedPhotoIds: [40] }])
})

// The worker

const photo = new File(['x'], 'a.jpg', { type: 'image/jpeg' })

function setLocation(getCurrentPosition: Geolocation['getCurrentPosition'] | undefined) {
  Object.defineProperty(navigator, 'geolocation', {
    configurable: true, value: getCurrentPosition && { getCurrentPosition },
  })
}

test.each([
  ['shared', (found: PositionCallback) => found({ coords: { latitude: 17.4, longitude: 78.5, accuracy: 9 } } as GeolocationPosition), '17.4'],
  ['refused', (_: PositionCallback, refuse?: PositionErrorCallback | null) => refuse?.({ code: 1 } as GeolocationPositionError), null],
  ['not supported', undefined, null],
])('a repair can be sent when the location is %s', async (_, locate, latitude) => {
  setLocation(locate)
  const resolved: FormData[] = []
  const user = open('/tasks/5', 'WORKER', {
    '/worker/tasks': ok([]),
    '/worker/tasks/5': ok({ issue: { ...issue, status: 'IN_PROGRESS' }, reports: [], disputes: [] }),
    '/issues/5/resolve': (config) => (resolved.push(config.data as FormData), { status: 204 }),
  })
  await user.upload(await screen.findByTestId('photo-input', {}, { timeout: 5000 }), photo)
  await user.click(await screen.findByRole('button', { name: 'Mark as repaired' }))
  expect(await screen.findByRole('heading', { name: 'No tasks right now' })).toBeInTheDocument()
  expect(resolved[0].get('latitude')).toBe(latitude)
  expect(resolved[0].get('accuracyM')).toBe(latitude && '9')
})

test('a worker starts a task, needs an after-photo, and hands the repair over', async () => {
  let status = 'ASSIGNED'
  const resolved: FormData[] = []
  const user = open('/tasks', 'WORKER', {
    '/worker/tasks': () => ({ status: 200, data: status === 'RESOLVED' ? [] : [{ ...issue, status }] }),
    '/worker/tasks/5': () => ({
      status: 200,
      data: {
        issue: { ...issue, status }, reports: [{ id: 9, description: 'Deep hole', createdAt: issue.createdAt, photoIds: [31] }],
        disputes: [{ round: 1, comment: 'It broke again', createdAt: issue.createdAt, photoIds: [] }],
      },
    }),
    '/issues/5/start': () => ((status = 'IN_PROGRESS'), { status: 204 }),
    '/issues/5/resolve': (config) => (resolved.push(config.data as FormData), (status = 'RESOLVED'), { status: 204 }),
  })
  await user.click(await screen.findByRole('link', { name: 'Pothole #5' }))
  await user.click(await screen.findByRole('button', { name: 'Start work' }, { timeout: 5000 }))
  expect(screen.getByText('It broke again')).toBeInTheDocument()
  await user.click(await screen.findByRole('button', { name: 'Mark as repaired' }))
  expect(screen.getByText('Add at least one photo of the finished work.')).toBeInTheDocument()
  expect(resolved).toHaveLength(0)

  await user.upload(screen.getByTestId('photo-input'), photo)
  await user.click(await screen.findByRole('button', { name: 'Mark as repaired' }))
  expect(await screen.findByRole('heading', { name: 'No tasks right now' })).toBeInTheDocument()
  expect(resolved[0].get('version')).toBe('3')
  expect(resolved[0].getAll('photos')).toHaveLength(1)
})

test('only workers have a task page', async () => {
  open('/tasks', 'DEPT_ADMIN', {})
  expect(await screen.findByRole('heading', { name: 'This page is for workers' })).toBeInTheDocument()
})

// The citizen's answer

const repaired = { id: 9, issueId: 5, category: 'Pothole', description: 'Deep hole', status: 'RESOLVED', closureReason: null, createdAt: '2026-12-30T10:00:00Z', latitude: 17.4, longitude: 78.5, photoIds: [] }
const fix = (change: object = {}) => ({ round: 2, afterPhotoIds: [40], myAnswer: null, mayAnswer: true, votes: { confirmed: 1, voters: 3, closesAt: '2027-01-07T10:00:00Z' }, ...change })

function openRepaired(change: object = {}, answer: { status: number; data?: unknown } = { status: 204 }) {
  const sent: FormData[] = []
  const user = open('/issues/5', 'CITIZEN', {
    '/reports/mine/5': () => ({ status: 200, data: [sent.length ? { ...repaired, status: 'CLOSED', closureReason: 'CITIZEN_VERIFIED' } : repaired] }),
    '/issues/5/timeline': ok([{ from: null, to: 'REPORTED', note: null, at: '2026-12-30T10:00:00Z' }]),
    '/issues/5/verification': (config) => {
      if (config.method === 'get') return { status: 200, data: fix(change) }
      sent.push(config.data as FormData)
      return answer
    },
  })
  return { sent, user }
}

test('home asks about a repair before anything else', async () => {
  open('/', 'CITIZEN', { '/reports/mine': ok({ items: [repaired, { ...repaired, id: 10, issueId: 6, status: 'REPORTED' }], page: 0, size: 10, totalItems: 2, totalPages: 1 }) })
  const question = await screen.findByRole('region', { name: 'Is it fixed? You decide' })
  expect(within(question).getByRole('link', { name: /Pothole/ })).toHaveAttribute('href', '/issues/5')
  expect(within(screen.getByRole('region', { name: 'My reports' })).getAllByRole('link')).toHaveLength(1)
})

test('a citizen confirms the repair and sees the new status', async () => {
  const { sent, user } = openRepaired()
  expect(await screen.findByText(/1 of 3 people have confirmed/)).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Yes, it is fixed' }))
  expect(await screen.findByText('Closed, verified')).toBeInTheDocument()
  expect([sent[0].get('round'), sent[0].get('confirmed')]).toEqual(['2', 'true'])
})

test('a dispute needs a photo', async () => {
  const { sent, user } = openRepaired()
  await user.click(await screen.findByRole('button', { name: 'No, it is not' }))
  await user.click(screen.getByRole('button', { name: 'Send and reopen' }))
  expect(screen.getByText(/Add at least one photo of the problem/)).toBeInTheDocument()
  expect(sent).toHaveLength(0)
  await user.upload(screen.getByTestId('photo-input'), photo)
  await user.type(screen.getByLabelText(/What is still wrong/), 'Still a hole')
  await user.click(await screen.findByRole('button', { name: 'Send and reopen' }))
  expect(await screen.findByText('Thank you. The issue is open again.')).toBeInTheDocument()
  expect([sent[0].get('confirmed'), sent[0].get('comment'), sent[0].getAll('photos').length]).toEqual(['false', 'Still a hole', 1])
})

test('an answer that comes too late explains itself and shows the current status', async () => {
  const { user } = openRepaired({}, { status: 409, data: { detail: 'This repair is no longer waiting for an answer.' } })
  await user.click(await screen.findByRole('button', { name: 'Yes, it is fixed' }))
  expect(await screen.findByText('This repair is no longer waiting for an answer.')).toBeInTheDocument()
  expect(await screen.findByText('Closed, verified')).toBeInTheDocument()
})

test.each([
  [{ myAnswer: true }, /You confirmed this repair/],
  [{ mayAnswer: false }, /Staff cannot judge a repair/],
])('someone who cannot answer gets no buttons', async (change, text) => {
  openRepaired(change)
  expect(await screen.findByText(text)).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Yes, it is fixed' })).not.toBeInTheDocument()
})

// Notifications

const message = { id: 1, issueId: 5, type: 'ISSUE_ALERT', message: 'Pothole #5 is overdue.', read: false, createdAt: '2026-12-30T10:00:00Z' }

function openNotifications(items: object[], extra: Record<string, Handler> = {}) {
  let unread = items.length
  const read: string[] = []
  const handler: Handler = (config) => {
    read.push(config.url ?? '')
    unread = 0
    return { status: 204 }
  }
  const user = open('/notifications', 'DEPT_ADMIN', {
    '/notifications': () => ({ status: 200, data: { items: items.map((n) => ({ ...n, read: unread === 0 })), page: 0, totalItems: items.length, totalPages: 1 } }),
    '/notifications/unread-count': () => ({ status: 200, data: { unread } }),
    '/notifications/1/read': handler,
    '/notifications/read-all': handler,
    '/issues/5': ok(details()),
    ...extra,
  })
  return { user, read }
}
// The phone bar and the sidebar are both in the page; a real screen shows only one of them.
const bells = (name: string) => screen.findAllByRole('link', { name })

test('opening a notification marks it as read, updates the count and shows the issue', async () => {
  const { user, read } = openNotifications([message])
  expect(await bells('Notifications, 1 unread')).toHaveLength(2)
  await user.click(await screen.findByRole('link', { name: /Unread: ?Pothole #5 is overdue/ }))
  await loaded()
  expect(read).toEqual(['/notifications/1/read'])
  expect(await bells('Notifications')).toHaveLength(2)
})

test('all notifications can be marked as read', async () => {
  const { user, read } = openNotifications([message])
  await user.click(await screen.findByRole('button', { name: 'Mark all as read' }))
  await waitFor(() => expect(screen.queryByRole('button', { name: 'Mark all as read' })).not.toBeInTheDocument())
  expect(read).toEqual(['/notifications/read-all'])
  expect(await bells('Notifications')).toHaveLength(2)
})

test('an empty notification page says what will appear', async () => {
  openNotifications([])
  expect(await screen.findByRole('heading', { name: 'No notifications yet' })).toBeInTheDocument()
})

test('a failed notification page can be tried again', async () => {
  let works = false
  const { user } = openNotifications([message], {
    '/notifications': () => (works ? { status: 200, data: { items: [message], page: 0, totalItems: 1, totalPages: 1 } } : { status: 500 }),
  })
  await screen.findByRole('heading', { name: 'Your notifications did not load' })
  works = true
  await user.click(screen.getByRole('button', { name: 'Try again' }))
  expect(await screen.findByText('Pothole #5 is overdue.')).toBeInTheDocument()
})

// The dashboard

const counts = { open: 0, overdue: 0, awaiting: 0, verified: 0, unverified: 0, rejected: 0 }
const weeks = [{ start: '2026-12-21', reported: 7, verified: 3, unverified: 1 }, { start: '2026-12-28', reported: 9, verified: 2, unverified: 0 }]
const summary = (change: object = {}) => ({
  totals: { open: 1200, overdue: 30, awaiting: 4, verified: 60, unverified: 40, rejected: 12 }, verifiedRate: 0.6, medianHours: 72, minimumSample: 10,
  categories: [{ id: 1, name: 'Pothole', counts: { ...counts, open: 1200, overdue: 30 } }],
  departments: [{ id: 1, name: 'Roads', counts }, { id: 2, name: 'Water', counts }],
  weeks,
  ...change,
})

test('the dashboard keeps unverified closures apart from the solved ones', async () => {
  open('/admin/dashboard', 'SUPER_ADMIN', { '/analytics/summary': ok(summary()) })
  expect(await screen.findByText('60%')).toBeInTheDocument()
  expect(screen.getByText(/60 confirmed by the reporters. 40 closed without enough answers/)).toBeInTheDocument()
  expect(screen.getByText('3 days')).toBeInTheDocument()
  expect(screen.getByText('1,200 open')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'By department' })).toBeInTheDocument()
  expect(screen.getByRole('row', { name: '21 Dec 7 3 1' })).toBeInTheDocument()
})

test('with little data the dashboard says so instead of showing a number', async () => {
  open('/admin/dashboard', 'DEPT_ADMIN', {
    '/analytics/summary': ok(summary({
      totals: { ...counts, verified: 1 }, verifiedRate: null, medianHours: null, departments: [{ id: 1, name: 'Roads', counts }],
    })),
  })
  expect(await screen.findAllByText('Not enough data yet')).toHaveLength(2)
  expect(screen.getByText(/needs 10 closed issues, and there is 1/)).toBeInTheDocument()
  expect(screen.queryByText(/%/)).not.toBeInTheDocument()
  expect(screen.getByText('Only Roads, since the first report.')).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'By department' })).not.toBeInTheDocument()
})

test('a failed dashboard can be tried again', async () => {
  let works = false
  const user = open('/admin/dashboard', 'DEPT_ADMIN', { '/analytics/summary': () => (works ? { status: 200, data: summary() } : { status: 500 }) })
  await screen.findByRole('heading', { name: 'The dashboard did not load' })
  works = true
  await user.click(screen.getByRole('button', { name: 'Try again' }))
  expect(await screen.findByText('60%')).toBeInTheDocument()
})
