import { Bell, ChartColumn, CircleUser, House, ListChecks, Map, Plus, SlidersHorizontal, Users, type LucideIcon } from 'lucide-react'
import { Link, NavLink, Outlet } from 'react-router'
import { Logo } from '../brand/Logo'
import { isAdmin, useSession } from '../auth/session'
import { useUnread } from '../features/notifications/useUnread'
import { ButtonLink } from './Button'
import { OfflineNote } from './OfflineNote'

export interface LayoutContext {
  refreshUnread: () => void
}

interface Place {
  to: string
  label: string
  icon: LucideIcon
}

const home: Place = { to: '/', label: 'Home', icon: House }
const map: Place = { to: '/map', label: 'Map', icon: Map }
const queue: Place = { to: '/admin', label: 'Queue', icon: ListChecks }
const tasks: Place = { to: '/tasks', label: 'Tasks', icon: ListChecks }
const dashboard: Place = { to: '/admin/dashboard', label: 'Dashboard', icon: ChartColumn }
const people: Place = { to: '/admin/staff', label: 'People', icon: Users }
const setup: Place = { to: '/admin/setup', label: 'Setup', icon: SlidersHorizontal }
const account: Place = { to: '/account', label: 'Account', icon: CircleUser }

/** Sidebar from 1024 px; below that a top bar with the bell, and bottom navigation. Reporting is one tap away in both. */
export function AppLayout() {
  const { user } = useSession()
  const { unread, refresh } = useUnread()
  const bellLabel = unread === 0 ? 'Notifications' : `Notifications, ${unread} unread`
  const context: LayoutContext = { refreshUnread: refresh }
  const afterReport = isAdmin(user) ? [queue, account] : user?.role === 'WORKER' ? [tasks, account] : [account]
  // On phones the other admin pages are tabs at the top of the queue: see AdminTabs.
  const sidebar = isAdmin(user) ? [queue, dashboard, people, ...(user?.role === 'SUPER_ADMIN' ? [setup] : []), account] : afterReport
  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-[15rem_minmax(0,1fr)]">
      <a href="#content" className="sr-only z-30 rounded-lg bg-surface px-4 py-3 font-semibold text-primary focus:not-sr-only focus:fixed focus:top-3 focus:left-3">
        Skip to content
      </a>

      <nav aria-label="Main" className="sticky top-0 hidden h-dvh flex-col border-r border-line bg-surface p-4 lg:flex">
        <Link to="/" aria-label="CivicFix, start page" className="rounded-lg px-2 py-3"><Logo /></Link>
        <ButtonLink to="/report" className="mt-4">
          <Plus className="size-5" aria-hidden="true" />Report a problem
        </ButtonLink>
        <ul className="mt-6 space-y-1">
          {[home, map, ...sidebar].map(({ to, label, icon: Icon }) => (
            <li key={to}>
              <NavLink to={to} end={to === '/' || to === '/admin'} className="flex min-h-12 items-center gap-3 rounded-lg px-3 font-semibold text-muted hover:bg-canvas aria-[current=page]:bg-primary-tint aria-[current=page]:text-primary">
                <Icon className="size-5" aria-hidden="true" />{label}
              </NavLink>
            </li>
          ))}
          <li>
            <NavLink to="/notifications" aria-label={bellLabel} className="flex min-h-12 items-center gap-3 rounded-lg px-3 font-semibold text-muted hover:bg-canvas aria-[current=page]:bg-primary-tint aria-[current=page]:text-primary">
              <Bell className="size-5" aria-hidden="true" />Notifications
              <Unread count={unread} className="ml-auto" />
            </NavLink>
          </li>
        </ul>
      </nav>

      <header className="flex items-center justify-between border-b border-line bg-surface px-5 py-1 lg:hidden">
        <Logo />
        <Link to="/notifications" aria-label={bellLabel} className="relative -mr-2 grid size-12 place-items-center rounded-lg text-primary">
          <Bell className="size-6" aria-hidden="true" />
          <Unread count={unread} className="absolute top-0 right-0" />
        </Link>
      </header>

      <main id="content" tabIndex={-1} className="pb-[calc(6.5rem+env(safe-area-inset-bottom))] outline-none lg:pb-0">
        <OfflineNote />
        <Outlet context={context} />
      </main>

      <nav aria-label="Main" className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-surface pb-[env(safe-area-inset-bottom)] lg:hidden">
        <ul className="mx-auto grid h-18 max-w-md auto-cols-fr grid-flow-col items-stretch">
          <li className="grid"><Tab {...home} /></li>
          <li className="grid"><Tab {...map} /></li>
          <li className="grid">
            <NavLink to="/report" className="flex flex-col items-center justify-center gap-0.5 text-caption font-semibold text-primary">
              <span className="grid h-9 w-16 place-items-center rounded-full bg-primary text-on-primary">
                <Plus className="size-6" aria-hidden="true" />
              </span>
              Report
            </NavLink>
          </li>
          {afterReport.map((place) => <li key={place.to} className="grid"><Tab {...place} /></li>)}
        </ul>
      </nav>
    </div>
  )
}

function Unread({ count, className }: { count: number; className: string }) {
  if (count === 0) return null
  return (
    <span aria-hidden="true" className={`grid h-6 min-w-6 place-items-center rounded-full bg-danger px-1.5 text-caption font-semibold text-on-primary ${className}`}>
      {count > 99 ? '99+' : count}
    </span>
  )
}

function Tab({ to, label, icon: Icon }: Place) {
  return (
    <NavLink to={to} end={to === '/'} className="group flex flex-col items-center justify-center gap-0.5 text-caption font-semibold text-muted aria-[current=page]:text-primary">
      <span className="grid h-9 w-16 place-items-center rounded-full group-aria-[current=page]:bg-primary-tint">
        <Icon className="size-6" aria-hidden="true" />
      </span>
      {label}
    </NavLink>
  )
}
