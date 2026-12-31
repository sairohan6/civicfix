import { createContext, useContext } from 'react'
import type { Credentials } from '../api/auth'
import type { Session, User } from '../api/client'

export interface SessionState {
  /** `restoring` while the refresh cookie is being tried after a page load. */
  status: 'restoring' | 'signedOut' | 'signedIn'
  user: User | null
  signIn: (credentials: Credentials) => Promise<void>
  signOut: () => Promise<void>
  /** After a password change, which ends the old session and answers with a new one. */
  adopt: (session: Session) => void
  updateUser: (user: User) => void
  /** From the last visit, before the cookie has been tried. Only for choosing what to draw first. */
  wasSignedIn: boolean
}

export const SessionContext = createContext<SessionState | null>(null)

export const isAdmin = (user: User | null) => user?.role === 'DEPT_ADMIN' || user?.role === 'SUPER_ADMIN'

export function useSession(): SessionState {
  const session = useContext(SessionContext)
  if (!session) throw new Error('useSession needs a SessionProvider above it')
  return session
}
