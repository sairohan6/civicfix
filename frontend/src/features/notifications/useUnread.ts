import { useCallback, useEffect, useState } from 'react'
import { getUnreadCount } from '../../api/notifications'

const everyMs = 30_000

/**
 * The number of unread notifications, asked for every 30 seconds while the tab is visible and at once
 * when the person returns to it. If a request fails, the last number stays.
 */
export function useUnread() {
  const [unread, setUnread] = useState(0)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const abort = new AbortController()
    const ask = () => {
      if (document.hidden) return
      getUnreadCount(abort.signal)
        .then((count) => !abort.signal.aborted && setUnread(count))
        .catch(() => {})
    }
    ask()
    const timer = setInterval(ask, everyMs)
    document.addEventListener('visibilitychange', ask)
    return () => {
      abort.abort()
      clearInterval(timer)
      document.removeEventListener('visibilitychange', ask)
    }
  }, [attempt])

  const refresh = useCallback(() => setAttempt((n) => n + 1), [])
  return { unread, refresh }
}
