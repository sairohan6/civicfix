import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import * as authApi from '../api/auth'
import { refreshSession, setAccessToken, setSessionEndedHandler, type Session, type User } from '../api/client'
import { clearDraft } from '../features/report/draft'
import { SessionContext, type SessionState } from './session'

const hint = 'civicfix-signed-in'

/** Not a secret and not trusted: it only avoids showing the wrong start page for a moment. */
function remember(signedIn: boolean) {
  try {
    if (signedIn) localStorage.setItem(hint, '1')
    else localStorage.removeItem(hint)
  } catch {
    // Storage is blocked. Nothing depends on this.
  }
}

function recall() {
  try {
    return localStorage.getItem(hint) !== null
  } catch {
    return false
  }
}

export function SessionProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [restoring, setRestoring] = useState(true)
  const [wasSignedIn] = useState(recall)

  useEffect(() => {
    let active = true
    setSessionEndedHandler(() => {
      remember(false)
      setUser(null)
    })
    refreshSession()
      .then((session) => {
        if (!active) return
        remember(true)
        setUser(session.user)
      })
      .catch(() => {}) // No valid cookie: stay signed out.
      .finally(() => active && setRestoring(false))
    return () => {
      active = false
    }
  }, [])

  const adopt = useCallback((session: Session) => {
    setAccessToken(session.accessToken)
    remember(true)
    setUser(session.user)
  }, [])

  const signIn = useCallback(async (credentials: authApi.Credentials) => adopt(await authApi.login(credentials)), [adopt])

  const signOut = useCallback(async () => {
    // If this fails the cookie is still valid, so the caller must not show the user as signed out.
    await authApi.logout()
    // The next person at this device must not find photos and places of the last one.
    if (user) await clearDraft(user.id)
    setAccessToken(null)
    remember(false)
    setUser(null)
  }, [user])

  const value = useMemo<SessionState>(
    () => ({ status: restoring ? 'restoring' : user ? 'signedIn' : 'signedOut', user, signIn, signOut, adopt, updateUser: setUser, wasSignedIn }),
    [restoring, user, signIn, signOut, adopt, wasSignedIn],
  )
  return <SessionContext value={value}>{children}</SessionContext>
}
