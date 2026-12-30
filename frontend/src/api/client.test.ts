import { beforeEach, expect, test, vi } from 'vitest'
import { fakeServer, sessionFor } from '../test/fakeServer'
import { api, refreshSession, setAccessToken, setSessionEndedHandler } from './client'

beforeEach(() => {
  setAccessToken('old')
  setSessionEndedHandler(() => {})
})

const needsNewToken = (config: { headers: { get(name: string): unknown } }) =>
  config.headers.get('Authorization') === 'Bearer new' ? { status: 200, data: 'ok' } : { status: 401 }

test('several expired requests share one refresh and are all retried', async () => {
  const calls = fakeServer({
    '/a': needsNewToken,
    '/b': needsNewToken,
    '/refresh': () => ({ status: 200, data: sessionFor('new') }),
  })

  const [a, b] = await Promise.all([api.get('/a'), api.get('/b')])

  expect([a.data, b.data]).toEqual(['ok', 'ok'])
  expect(calls.filter((path) => path === '/refresh')).toHaveLength(1)
})

test('a request that still gets 401 after a refresh is not retried forever', async () => {
  const calls = fakeServer({
    '/a': () => ({ status: 401 }),
    '/refresh': () => ({ status: 200, data: sessionFor('new') }),
  })

  await expect(api.get('/a')).rejects.toMatchObject({ response: { status: 401 } })
  expect(calls).toEqual(['/a', '/refresh', '/a'])
})

test('a rejected refresh ends the session, but a server error does not', async () => {
  const ended = vi.fn()
  setSessionEndedHandler(ended)

  fakeServer({ '/a': () => ({ status: 401 }), '/refresh': () => ({ status: 503 }) })
  await expect(api.get('/a')).rejects.toThrow()
  expect(ended).not.toHaveBeenCalled()

  fakeServer({ '/a': () => ({ status: 401 }), '/refresh': () => ({ status: 401 }) })
  await expect(api.get('/a')).rejects.toThrow()
  expect(ended).toHaveBeenCalledOnce()
})

test('a later refresh sends a new request', async () => {
  const calls = fakeServer({ '/refresh': () => ({ status: 200, data: sessionFor('new') }) })
  await refreshSession()
  await refreshSession()
  expect(calls).toHaveLength(2)
})
