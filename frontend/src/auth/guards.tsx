import { Navigate, Outlet } from 'react-router'
import { AppLayout } from '../components/AppLayout'
import { PublicLayout } from '../components/PublicLayout'
import { isAdmin, useSession } from './session'

export function RequireSession() {
  const { status } = useSession()
  if (status === 'restoring') return <Restoring />
  return status === 'signedIn' ? <Outlet /> : <Navigate to="/login" replace />
}

/** Login and register pages: someone already signed in goes straight home. */
export function RequireSignedOut() {
  const { status } = useSession()
  if (status === 'restoring') return <Restoring />
  return status === 'signedOut' ? <Outlet /> : <Navigate to="/" replace />
}

/** Only hides pages. The server checks the role again on every request. */
export function RequireAdmin() {
  const { user } = useSession()
  return isAdmin(user) ? <Outlet /> : <Navigate to="/" replace />
}

export function RequireWorker() {
  const { user } = useSession()
  return user?.role === 'WORKER' ? <Outlet /> : <Navigate to="/" replace />
}

/** The map is public: members keep their navigation, visitors get a plain header. */
export function MapLayout() {
  const { status } = useSession()
  if (status === 'restoring') return <Restoring />
  return status === 'signedIn' ? <AppLayout /> : <PublicLayout />
}

function Restoring() {
  return (
    <p role="status" className="p-8 text-center text-muted">
      Loading…
    </p>
  )
}
