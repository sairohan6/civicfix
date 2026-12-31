import { Plus } from 'lucide-react'
import { useSession } from '../../auth/session'
import { ButtonLink } from '../../components/Button'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { MyReports } from '../report/MyReports'

export function HomePage() {
  const { user } = useSession()
  return (
    <Page>
      <PageHeader title={`Hello, ${user?.fullName ?? ''}`}
        actions={<ButtonLink to="/report"><Plus className="size-5" aria-hidden="true" />Report a problem</ButtonLink>} />
      <MyReports />
    </Page>
  )
}
