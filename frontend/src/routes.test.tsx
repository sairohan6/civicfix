import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { StrictMode } from 'react'
import { MemoryRouter } from 'react-router'
import { expect, test } from 'vitest'
import { SessionProvider } from './auth/SessionProvider'
import { AppRoutes } from './routes'
import { fakeServer, sessionFor } from './test/fakeServer'

function open(path: string) {
  render(
    <StrictMode>
      <MemoryRouter initialEntries={[path]}>
        <SessionProvider>
          <AppRoutes />
        </SessionProvider>
      </MemoryRouter>
    </StrictMode>,
  )
}

const noCookie = () => ({ status: 401 })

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
  expect(calls).toEqual(['/refresh'])
})

test('registering signs the new citizen in, and signing out returns to sign in', async () => {
  fakeServer({
    '/refresh': noCookie,
    '/register': () => ({ status: 201 }),
    '/login': () => ({ status: 200, data: sessionFor('t') }),
    '/logout': () => ({ status: 204 }),
  })
  open('/register')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Full name'), 'Asha')
  await user.type(screen.getByLabelText('Email'), 'asha@example.com')
  await user.type(screen.getByLabelText('Password'), 'correct horse')
  await user.click(screen.getByRole('button', { name: 'Create account' }))
  expect(await screen.findByRole('heading', { name: 'Hello, Asha' })).toBeInTheDocument()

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
