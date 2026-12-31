import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { fakeServer } from '../../test/fakeServer'
import { useUnread } from './useUnread'

let hidden = false

beforeEach(() => {
  vi.useFakeTimers()
  hidden = false
  vi.spyOn(document, 'hidden', 'get').mockImplementation(() => hidden)
})
afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
})

const wait = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))

test('the count refreshes every 30 seconds, and keeps its value when a request fails', async () => {
  const answers = [{ status: 200, data: { unread: 1 } }, { status: 200, data: { unread: 2 } }, { status: 500 }]
  const calls = fakeServer({ '/notifications/unread-count': () => answers.shift() ?? { status: 500 } })
  const { result, unmount } = renderHook(() => useUnread())
  await wait(0)
  expect(result.current.unread).toBe(1)
  await wait(29_000)
  expect(calls).toHaveLength(1)
  await wait(1_000)
  expect(result.current.unread).toBe(2)
  await wait(30_000)
  expect(calls).toHaveLength(3)
  expect(result.current.unread).toBe(2)
  unmount()
  await wait(60_000)
  expect(calls).toHaveLength(3)
})

test('a hidden tab does not ask, and asks at once when it is shown again', async () => {
  const calls = fakeServer({ '/notifications/unread-count': () => ({ status: 200, data: { unread: 1 } }) })
  renderHook(() => useUnread())
  await wait(0)
  hidden = true
  await wait(90_000)
  expect(calls).toHaveLength(1)
  hidden = false
  act(() => void document.dispatchEvent(new Event('visibilitychange')))
  await wait(0)
  expect(calls).toHaveLength(2)
})
