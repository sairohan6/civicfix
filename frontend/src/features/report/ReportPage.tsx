import { ButtonLink } from '../../components/Button'
import { EmptyState } from '../../components/EmptyState'
import { PageHeader } from '../../components/PageHeader'

/** UNFINISHED: the form is the next step of milestone 2. */
export function ReportPage() {
  return (
    <div className="mx-auto max-w-3xl px-5 py-6 lg:px-10 lg:py-10">
      <PageHeader title="Report a problem" />
      <div className="mt-5">
        <EmptyState title="The report form is not ready yet"
          action={<ButtonLink to="/" variant="secondary">Back to home</ButtonLink>}>
          <p>It is being built now. Nothing can be sent from this page.</p>
        </EmptyState>
      </div>
    </div>
  )
}
