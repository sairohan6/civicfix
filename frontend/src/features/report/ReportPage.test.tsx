import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { InternalAxiosRequestConfig } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { SessionProvider } from '../../auth/SessionProvider'
import { ToastProvider } from '../../components/ToastProvider'
import { AppRoutes } from '../../routes'
import { fakeServer, sessionFor } from '../../test/fakeServer'

const photo = (name = 'a.jpg', type = 'image/jpeg') => new File(['x'], name, { type })
const emptyPage = { status: 200, data: { items: [], page: 0, size: 10, totalItems: 0, totalPages: 0 } }
type Reply = (config: InternalAxiosRequestConfig) => { status: number; data?: unknown }
type User = ReturnType<typeof userEvent.setup>

function gps(answer: (ok: PositionCallback, fail: PositionErrorCallback) => void) {
  Object.defineProperty(navigator, 'geolocation', { configurable: true, value: { getCurrentPosition: answer } })
}
const reading = (latitude: number, longitude: number, accuracy: number) =>
  ({ coords: { latitude, longitude, accuracy } }) as GeolocationPosition

const nearbyIssue = { id: 42, categoryId: 7, category: 'Water leak', status: 'ASSIGNED', distanceM: 8, reportedAt: '2026-12-30T10:00:00Z', reporters: 3, reportedByMe: false }

async function openForm(submit: Reply = () => ({ status: 201 }), nearby: object[] = [], others: object[] = []) {
  const sent: InternalAxiosRequestConfig[] = []
  fakeServer({
    '/refresh': () => ({ status: 200, data: sessionFor('t') }),
    '/logout': () => ({ status: 204 }),
    '/categories': () => ({ status: 200, data: [{ id: 7, name: 'Water leak' }, { id: 8, name: 'Pothole' }] }),
    '/reports/mine': () => emptyPage,
    '/issues/nearby': () => ({ status: 200, data: { sameCategory: nearby, otherCategories: others } }),
    '/reports': (config) => {
      sent.push(config)
      return submit(config)
    },
  })
  render(
    <MemoryRouter initialEntries={['/report']}>
      <SessionProvider><ToastProvider><AppRoutes /></ToastProvider></SessionProvider>
    </MemoryRouter>,
  )
  await screen.findByRole('group', { name: 'What is the problem?' }, { timeout: 5000 })
  return { sent, user: userEvent.setup({ applyAccept: false }) }
}

const press = (user: User, name: string) => user.click(screen.getByRole('button', { name }))
const atStep = (name: string) => screen.findByRole('heading', { name: new RegExp(name) })

async function describeProblem(user: User) {
  await user.click(screen.getByRole('radio', { name: 'Water leak' }))
  await user.type(screen.getByLabelText('Describe it'), 'Pipe leaking by the gate')
  await press(user, 'Continue')
  await atStep('Show it')
}

async function toPlace(user: User) {
  await describeProblem(user)
  await user.upload(screen.getByTestId('photo-input'), photo())
  await screen.findByRole('img', { name: 'Photo 1' })
  await press(user, 'Continue')
  await atStep('Mark the place')
}

async function toPlaceWithPin(user: User) {
  await toPlace(user)
  await press(user, 'Put pin at map centre')
}

async function toCheck(user: User) {
  await toPlaceWithPin(user)
  await press(user, 'Continue')
  await atStep('Check and send')
}

beforeEach(() => vi.stubGlobal('isSecureContext', true))
afterEach(() => vi.unstubAllGlobals())

test('four steps send a report with a GPS reading and return home', async () => {
  gps((ok) => ok(reading(17.4, 78.5, 12)))
  const { sent, user } = await openForm()
  await toPlace(user)
  await press(user, 'Use my location')
  expect(screen.getByText(/within about 12 m/)).toBeInTheDocument()
  await press(user, 'Continue')
  await atStep('Check and send')
  expect(screen.getByText('Pipe leaking by the gate')).toBeInTheDocument()
  expect(sent).toHaveLength(0)
  await press(user, 'Send report')

  expect(await screen.findByText('Your report was sent.')).toBeInTheDocument()
  const form = sent[0].data as FormData
  expect([form.get('categoryId'), form.get('latitude'), form.get('longitude'), form.get('gpsAccuracyM')])
    .toEqual(['7', '17.4', '78.5', '12'])
  expect(form.getAll('photos')).toHaveLength(1)
  expect(sent[0].headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
})

test('a report can be sent with the pin alone when GPS is blocked', async () => {
  gps((_, fail) => fail({ code: 1, PERMISSION_DENIED: 1 } as GeolocationPositionError))
  const { sent, user } = await openForm()
  await toPlace(user)
  await press(user, 'Use my location')
  expect(screen.getByText(/Location is blocked/)).toBeInTheDocument()
  await press(user, 'Put pin at map centre')
  await press(user, 'Continue')
  await press(user, 'Send report')

  expect(await screen.findByText('Your report was sent.')).toBeInTheDocument()
  const form = sent[0].data as FormData
  expect(form.get('latitude')).toBe('17.385')
  expect(form.has('gpsAccuracyM')).toBe(false)
})

test('a slow GPS answer does not move a pin placed meanwhile', async () => {
  let answer: PositionCallback = () => {}
  gps((ok) => (answer = ok))
  const { user } = await openForm()
  await toPlace(user)
  await press(user, 'Use my location')
  await press(user, 'Put pin at map centre')
  answer(reading(1, 1, 5))
  await waitFor(() => expect(screen.getByText('Location set with the pin.')).toBeInTheDocument())
})

test('every step names its gaps before it lets anyone on', async () => {
  const { sent, user } = await openForm()
  await press(user, 'Continue')
  expect(screen.getByText('Choose a category.')).toBeInTheDocument()
  expect(screen.getByText('Use 10 to 2000 characters.')).toBeInTheDocument()
  await waitFor(() => expect(screen.getByRole('group', { name: 'What is the problem?' })).toHaveFocus())

  await describeProblem(user)
  expect(screen.queryByText('Choose a category.')).not.toBeInTheDocument()
  await press(user, 'Continue')
  expect(screen.getByText('Add at least one photo.')).toBeInTheDocument()
  await user.upload(screen.getByTestId('photo-input'), photo())
  await waitFor(() => expect(screen.queryByText('Add at least one photo.')).not.toBeInTheDocument())
  await press(user, 'Continue')
  await atStep('Mark the place')
  await press(user, 'Continue')
  expect(screen.getByText('Set the location.')).toBeInTheDocument()
  expect(sent).toHaveLength(0)
})

test('each step moves the focus to its heading, and going back keeps the answers', async () => {
  const { user } = await openForm()
  await toCheck(user)
  expect(await atStep('Check and send')).toHaveFocus()
  await user.click(screen.getByRole('button', { name: 'Change problem' }))
  expect(screen.getByRole('radio', { name: 'Water leak' })).toBeChecked()
  expect(screen.getByLabelText('Describe it')).toHaveValue('Pipe leaking by the gate')
})

test('a started report survives a reload, and can be thrown away', async () => {
  const { user } = await openForm()
  await describeProblem(user)
  cleanup()

  const again = await openForm()
  expect(screen.getByText('We kept what you had already filled in.')).toBeInTheDocument()
  expect(screen.getByRole('radio', { name: 'Water leak' })).toBeChecked()
  expect(screen.getByLabelText('Describe it')).toHaveValue('Pipe leaking by the gate')
  await press(again.user, 'Start again')
  await waitFor(() => expect(screen.getByLabelText('Describe it')).toHaveValue(''))
  expect(screen.queryByText(/We kept/)).not.toBeInTheDocument()
})

test('signing out removes the draft from the device, and sending it does too', async () => {
  const { user } = await openForm()
  await describeProblem(user)
  expect(Object.keys(localStorage)).toContain('civicfix-draft-1')
  await user.click(screen.getAllByRole('link', { name: 'Account' })[0])
  await user.click(await screen.findByRole('button', { name: 'Sign out' }))
  await waitFor(() => expect(Object.keys(localStorage)).toEqual([]))
  cleanup()

  const again = await openForm()
  await toCheck(again.user)
  await press(again.user, 'Send report')
  await screen.findByText('Your report was sent.')
  expect(Object.keys(localStorage)).not.toContain('civicfix-draft-1')
})

test('sending again after a failure uses the same idempotency key and keeps the form', async () => {
  let working = false
  const { sent, user } = await openForm(() => ({ status: working ? 201 : 500 }))
  await toCheck(user)
  await press(user, 'Send report')
  expect(await screen.findByRole('alert')).toHaveTextContent(/saved on this device/)
  expect(screen.getByText('Pipe leaking by the gate')).toBeInTheDocument()
  working = true
  await press(user, 'Try again')
  expect(await screen.findByText('Your report was sent.')).toBeInTheDocument()
  expect(sent[1].headers.get('Idempotency-Key')).toBe(sent[0].headers.get('Idempotency-Key'))
})

test('photos: wrong types and a fourth photo are refused, and one can be removed', async () => {
  const { user } = await openForm()
  await describeProblem(user)
  const input = screen.getByTestId('photo-input')
  await user.upload(input, photo('a.heic', 'image/heic'))
  expect(await screen.findByText('Photos must be JPEG or PNG files.')).toBeInTheDocument()
  await user.upload(input, [photo('1.jpg'), photo('2.jpg'), photo('3.jpg'), photo('4.jpg')])
  expect(await screen.findByText(/Only 3 photos/)).toBeInTheDocument()
  const group = screen.getByRole('group', { name: 'Photos' })
  expect(within(group).getAllByRole('img')).toHaveLength(3)
  await press(user, 'Remove photo 2')
  expect(within(group).getAllByRole('img')).toHaveLength(2)
})

test('a server field error opens the step with that question', async () => {
  const { user } = await openForm(() => ({
    status: 400,
    data: { detail: 'Some fields are not valid.', errors: { photos: 'This photo could not be read. Try another one.' } },
  }))
  await toCheck(user)
  await press(user, 'Send report')
  await atStep('Show it')
  expect(within(screen.getByRole('group', { name: 'Photos' })).getByText(/could not be read/)).toBeInTheDocument()
})

test('nearby issues need an answer, and joining sends the chosen one', async () => {
  const { sent, user } = await openForm(undefined, [nearbyIssue])
  await toPlaceWithPin(user)
  const same = await screen.findByRole('radio', { name: /Yes, it is this problem.*Assigned.*8 m away.*3 people/ })
  expect(same).not.toBeChecked()
  await press(user, 'Continue')
  expect(screen.getByText(/Choose one/)).toBeInTheDocument()

  await user.click(same)
  await press(user, 'Continue')
  expect(await screen.findByText(/You join issue #42/)).toBeInTheDocument()
  await press(user, 'Send report')
  expect(await screen.findByText('Your report was sent.')).toBeInTheDocument()
  const form = sent[0].data as FormData
  expect(form.get('joinIssueId')).toBe('42')
  expect(form.has('seenIssueIds')).toBe(false)
})

test('a different problem tells the server which issues were seen', async () => {
  const { sent, user } = await openForm(undefined, [nearbyIssue, { ...nearbyIssue, id: 43 }])
  await toPlaceWithPin(user)
  await user.click(await screen.findByRole('radio', { name: 'No, mine is a different problem' }))
  await press(user, 'Continue')
  await press(user, 'Send report')
  expect(await screen.findByText('Your report was sent.')).toBeInTheDocument()
  const form = sent[0].data as FormData
  expect(form.getAll('seenIssueIds')).toEqual(['42', '43'])
  expect(form.has('joinIssueId')).toBe(false)
})

test('an issue I already reported cannot be joined again', async () => {
  const { user } = await openForm(undefined, [{ ...nearbyIssue, reportedByMe: true }])
  await toPlaceWithPin(user)
  expect(await screen.findByRole('radio', { name: /already reported this one/ })).toBeDisabled()
})

test('a conflict from the server shows its candidates, keeps the form and asks', async () => {
  let conflicts = 1
  const { sent, user } = await openForm(() =>
    conflicts-- > 0
      ? { status: 409, data: { detail: 'Someone has already reported a problem here.', candidates: [nearbyIssue] } }
      : { status: 201 },
  )
  await toCheck(user)
  await press(user, 'Send report')
  await atStep('Mark the place')
  expect(screen.getByText('Someone has already reported a problem here.')).toBeInTheDocument()
  await user.click(screen.getByRole('radio', { name: 'No, mine is a different problem' }))
  await press(user, 'Continue')
  expect(screen.getByText('Pipe leaking by the gate')).toBeInTheDocument()
  await press(user, 'Send report')
  expect(await screen.findByText('Your report was sent.')).toBeInTheDocument()
  expect((sent[1].data as FormData).getAll('seenIssueIds')).toEqual(['42'])
})

const pothole = { ...nearbyIssue, id: 50, categoryId: 8, category: 'Pothole' }

test('issues of other categories are shown but never block sending', async () => {
  const { sent, user } = await openForm(undefined, [], [pothole])
  await toPlaceWithPin(user)
  expect(await screen.findByRole('heading', { name: 'Also reported at this spot' })).toBeInTheDocument()
  await press(user, 'Continue')
  await press(user, 'Send report')
  expect(await screen.findByText('Your report was sent.')).toBeInTheDocument()
  const form = sent[0].data as FormData
  expect([form.get('categoryId'), form.has('joinIssueId'), form.has('seenIssueIds')]).toEqual(['7', false, false])
})

test('switching to the other category changes the report and keeps the rest', async () => {
  const { user } = await openForm(undefined, [], [pothole])
  await toPlaceWithPin(user)
  await user.click(await screen.findByRole('button', { name: 'Switch to Pothole' }))
  expect(await atStep('Mark the place')).toHaveFocus()
  await press(user, 'Continue')
  await atStep('Check and send')
  expect(screen.getByText('Pothole')).toBeInTheDocument()
  expect(screen.getByText('Pipe leaking by the gate')).toBeInTheDocument()
})
