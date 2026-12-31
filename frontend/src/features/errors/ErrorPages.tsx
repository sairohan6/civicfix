import { Compass, Lock } from 'lucide-react'
import { useSession } from '../../auth/session'
import { ButtonLink } from '../../components/Button'
import { EmptyState } from '../../components/EmptyState'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { roleNames } from '../../components/roleNames'

function Ways() {
  return (
    <div className="flex flex-wrap gap-3">
      <ButtonLink to="/">Go to the start page</ButtonLink>
      <ButtonLink to="/map" variant="secondary">See the map</ButtonLink>
    </div>
  )
}

export function NotFoundPage({ children }: { children?: string }) {
  return (
    <Page>
      <PageHeader title="Page not found" />
      <div className="mt-5">
        <EmptyState title="There is nothing at this address" icon={Compass} action={<Ways />}>
          <p>{children ?? 'The link may be old or mistyped.'}</p>
        </EmptyState>
      </div>
    </Page>
  )
}

export function NoPermissionPage({ needs }: { needs: string }) {
  const { user } = useSession()
  return (
    <Page>
      <PageHeader title="You cannot open this page" />
      <div className="mt-5">
        <EmptyState title={`This page is for ${needs}`} icon={Lock} action={<Ways />}>
          <p>
            You are signed in as {user?.fullName} ({user && roleNames[user.role].toLowerCase()}). If you were just given
            a new role, sign out and in again.
          </p>
        </EmptyState>
      </div>
    </Page>
  )
}
