import { Outlet } from 'react-router'
import { Logo } from '../brand/Logo'
import { ButtonLink } from './Button'
import { Link } from 'react-router'
import { OfflineNote } from './OfflineNote'

/** For pages that need no account. */
export function PublicLayout() {
  return (
    <div className="flex min-h-dvh flex-col [--header:4.5rem]">
      <a href="#content" className="sr-only z-30 rounded-lg bg-surface px-4 py-3 font-semibold text-primary focus:not-sr-only focus:fixed focus:top-3 focus:left-3">
        Skip to content
      </a>
      <header className="flex min-h-18 items-center justify-between gap-2 border-b border-line bg-surface px-5 lg:px-10">
        <Link to="/" aria-label="CivicFix, start page" className="rounded-lg py-2"><Logo /></Link>
        <nav aria-label="Main" className="flex items-center gap-1 sm:gap-3">
          <Link to="/map" className="inline-flex min-h-12 items-center px-3 font-semibold text-primary hover:underline">Map</Link>
          <ButtonLink to="/login" variant="secondary">Sign in</ButtonLink>
        </nav>
      </header>
      <OfflineNote />
      <main id="content" tabIndex={-1} className="flex-1 outline-none"><Outlet /></main>
    </div>
  )
}
