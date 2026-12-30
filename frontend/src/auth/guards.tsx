import { Navigate, Outlet } from 'react-router'
import { useSession } from './session'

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

function Restoring() {
  return (
    <p role="status" className="p-8 text-center text-slate-600">
      Loading…
    </p>
  )
}
