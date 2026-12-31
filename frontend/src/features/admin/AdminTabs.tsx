import { NavLink } from 'react-router'
import { useSession } from '../../auth/session'

/** The bar at the bottom of a phone has no room for the other admin pages. Wide screens have the sidebar. */
export function AdminTabs() {
  const { user } = useSession()
  const pages = [['/admin', 'Queue'], ['/admin/dashboard', 'Dashboard'], ['/admin/staff', 'People']]
  if (user?.role === 'SUPER_ADMIN') pages.push(['/admin/setup', 'Setup'])
  return (
    <nav aria-label="Admin pages" className="-mx-5 -mt-6 mb-5 overflow-x-auto border-b border-line bg-surface px-3 lg:hidden">
      <ul className="flex">
        {pages.map(([to, label]) => (
          <li key={to}>
            <NavLink to={to} end className="inline-flex min-h-12 items-center border-b-3 border-transparent px-3 font-semibold text-muted -outline-offset-3 aria-[current=page]:border-primary aria-[current=page]:text-primary">
              {label}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  )
}
