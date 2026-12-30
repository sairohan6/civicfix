import { Plus } from 'lucide-react'
import { useEffect, useState } from 'react'
import { toProblem } from '../../api/problem'
import { getMyReports, type MyReport, type Page } from '../../api/reports'
import { useSession } from '../../auth/session'
import { Button, ButtonLink } from '../../components/Button'
import { Card } from '../../components/Card'
import { EmptyState } from '../../components/EmptyState'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'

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

type Load = { state: 'loading' } | { state: 'failed'; message: string } | { state: 'ready'; page: Page<MyReport> }

function MyReports() {
  const [load, setLoad] = useState<Load>({ state: 'loading' })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const abort = new AbortController()
    getMyReports(abort.signal)
      .then((page) => setLoad({ state: 'ready', page }))
      .catch((error: unknown) => {
        if (!abort.signal.aborted) setLoad({ state: 'failed', message: toProblem(error).message })
      })
    return () => abort.abort()
  }, [attempt])

  if (load.state === 'loading') return <CardListSkeleton label="Loading your reports" />

  if (load.state === 'failed') {
    return (
      <EmptyState title="Your reports did not load" action={
        <Button variant="secondary" onClick={() => { setLoad({ state: 'loading' }); setAttempt((n) => n + 1) }}>
          Try again
        </Button>
      }>
        <p role="alert">{load.message}</p>
      </EmptyState>
    )
  }

  if (load.page.items.length === 0) {
    return (
      <EmptyState title="You have not reported anything yet">
        <p>Your reports will be listed here with their current status. This is what happens to each one:</p>
        <ol className="mt-4 grid gap-4 text-ink sm:grid-cols-3">
          <Step title="You report it">Add a photo and mark the place on a map.</Step>
          <Step title="The team works on it">You can see when it is reviewed, assigned and in progress.</Step>
          <Step title="You check the fix">Confirm that it is done, or dispute it with a photo.</Step>
        </ol>
      </EmptyState>
    )
  }

  return (
    <ul className="space-y-3">
      {load.page.items.map((report) => (
        <li key={report.id}>
          <Card>
            <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
              <h3 className="font-semibold">{report.category}</h3>
              <StatusBadge status={report.status} closureReason={report.closureReason} />
            </div>
            <p className="mt-2 line-clamp-2 break-words text-muted">{report.description}</p>
            <p className="mt-2 text-caption text-muted">
              Reported on <time dateTime={report.createdAt}>{formatDate(report.createdAt)}</time>
            </p>
          </Card>
        </li>
      ))}
    </ul>
  )
}

function Step({ title, children }: { title: string; children: string }) {
  return (
    <li className="border-t-2 border-primary pt-3">
      <p className="font-semibold">{title}</p>
      <p className="mt-0.5 text-caption text-muted">{children}</p>
    </li>
  )
}

function formatDate(iso: string) {
  return new Date(iso).toLocaleDateString('en-IN', { day: 'numeric', month: 'long', year: 'numeric' })
}
