import { Outlet } from 'react-router'
import { Logo } from '../brand/Logo'
import { ButtonLink } from './Button'

/** For pages that need no account. */
export function PublicLayout() {
  return (
    <div className="min-h-dvh">
      <header className="flex items-center justify-between gap-4 border-b border-line bg-surface px-5 py-3 lg:px-10">
        <Logo />
        <ButtonLink to="/login" variant="secondary">Sign in</ButtonLink>
      </header>
      <main className="pb-12"><Outlet /></main>
    </div>
  )
}
