import { Navigate, Outlet, useLocation } from 'react-router'
import { AppLayout } from '../components/AppLayout'
import { PublicLayout } from '../components/PublicLayout'
import { HomePage } from '../features/home/HomePage'
import { LandingPage } from '../features/landing/LandingPage'
import { NoPermissionPage } from '../features/errors/ErrorPages'
import { isAdmin, useSession } from './session'

export function RequireSession() {
  const { status } = useSession()
  const location = useLocation()
  if (status === 'restoring') return <Restoring />
  // After signing in, people continue where they wanted to go.
  return status === 'signedIn' ? <Outlet /> : <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
}

/** Login and register pages: someone already signed in moves on. */
export function RequireSignedOut() {
  const { status } = useSession()
  const from = (useLocation().state as { from?: string } | null)?.from
  if (status === 'restoring') return <Restoring />
  return status === 'signedOut' ? <Outlet /> : <Navigate to={from ?? '/'} replace />
}

/** Only hides pages. The server checks the role again on every request. */
export function RequireAdmin() {
  const { user } = useSession()
  return isAdmin(user) ? <Outlet /> : <NoPermissionPage needs="admins" />
}

export function RequireSuperAdmin() {
  const { user } = useSession()
  return user?.role === 'SUPER_ADMIN' ? <Outlet /> : <NoPermissionPage needs="super admins" />
}

export function RequireWorker() {
  const { user } = useSession()
  return user?.role === 'WORKER' ? <Outlet /> : <NoPermissionPage needs="workers" />
}

/** For pages open to everyone: members keep their navigation, visitors get a plain header. */
export function OpenLayout() {
  const { status, wasSignedIn } = useSession()
  if (status === 'restoring' && wasSignedIn) return <Restoring />
  return status === 'signedIn' ? <AppLayout /> : <PublicLayout />
}

/** The start page: your own reports, or what CivicFix is. */
export function StartPage() {
  return useSession().user ? <HomePage /> : <LandingPage />
}

function Restoring() {
  return <p role="status" className="p-8 text-center text-muted">Loading…</p>
}
