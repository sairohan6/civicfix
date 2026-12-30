import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import * as authApi from '../api/auth'
import { refreshSession, setAccessToken, setSessionEndedHandler, type User } from '../api/client'
import { SessionContext, type SessionState } from './session'

export function SessionProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [restoring, setRestoring] = useState(true)

  useEffect(() => {
    let active = true
    setSessionEndedHandler(() => setUser(null))
    refreshSession()
      .then((session) => active && setUser(session.user))
      .catch(() => {}) // No valid cookie: stay signed out.
      .finally(() => active && setRestoring(false))
    return () => {
      active = false
    }
  }, [])

  const signIn = useCallback(async (credentials: authApi.Credentials) => {
    const session = await authApi.login(credentials)
    setAccessToken(session.accessToken)
    setUser(session.user)
  }, [])

  const signOut = useCallback(async () => {
    // If this fails the cookie is still valid, so the caller must not show the user as signed out.
    await authApi.logout()
    setAccessToken(null)
    setUser(null)
  }, [])

  const value = useMemo<SessionState>(
    () => ({ status: restoring ? 'restoring' : user ? 'signedIn' : 'signedOut', user, signIn, signOut }),
    [restoring, user, signIn, signOut],
  )
  return <SessionContext value={value}>{children}</SessionContext>
}
