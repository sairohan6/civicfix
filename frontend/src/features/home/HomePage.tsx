import { Plus } from 'lucide-react'
import { useSession } from '../../auth/session'
import { ButtonLink } from '../../components/Button'
import { PageHeader } from '../../components/PageHeader'
import { MyReports } from '../report/MyReports'

export function HomePage() {
  const { user } = useSession()
  return (
    <div className="mx-auto max-w-3xl px-5 py-6 lg:px-10 lg:py-10">
      <PageHeader title={`Hello, ${user?.fullName ?? ''}`} />
      <section className="mt-5 rounded-xl bg-primary p-5 text-on-primary sm:flex sm:items-center sm:justify-between sm:gap-6 sm:p-6">
        <div>
          <h2 className="text-heading">Seen something that needs fixing?</h2>
          <p className="mt-1 text-on-primary-muted">A photo, a place and a few words are enough.</p>
        </div>
        <ButtonLink to="/report" variant="inverted" className="mt-4 w-full shrink-0 sm:mt-0 sm:w-auto">
          <Plus className="size-5" aria-hidden="true" />Report a problem
        </ButtonLink>
      </section>
      <section className="mt-8" aria-labelledby="my-reports">
        <h2 id="my-reports" className="mb-3 text-heading">My reports</h2>
        <MyReports />
      </section>
    </div>
  )
}
