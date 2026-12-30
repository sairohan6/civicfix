import { useEffect, useState } from 'react'
import { toProblem } from '../../api/problem'
import { getMyReports, type MyReport } from '../../api/reports'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { EmptyState } from '../../components/EmptyState'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'
import { ReportPhoto } from './ReportPhoto'

export function MyReports() {
  const [reports, setReports] = useState<MyReport[]>([])
  const [totalPages, setTotalPages] = useState<number | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  // A new object starts a load, also when the same page is tried again.
  const [request, setRequest] = useState({ page: 0 })
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const abort = new AbortController()
    getMyReports(request.page, abort.signal)
      .then((page) => {
        // A report sent meanwhile shifts the pages, so one report can arrive twice.
        setReports((before) => [...before, ...page.items.filter((item) => !before.some((b) => b.id === item.id))])
        setTotalPages(page.totalPages)
        setLoading(false)
      })
      .catch((error: unknown) => {
        if (abort.signal.aborted) return
        setFailure(toProblem(error).message)
        setLoading(false)
      })
    return () => abort.abort()
  }, [request])

  function load(page: number) {
    setFailure(null)
    setLoading(true)
    setRequest({ page })
  }

  if (totalPages === null) {
    return failure ? (
      <EmptyState title="Your reports did not load"
        action={<Button variant="secondary" onClick={() => load(0)}>Try again</Button>}>
        <p role="alert">{failure}</p>
      </EmptyState>
    ) : (
      <CardListSkeleton label="Loading your reports" />
    )
  }

  if (reports.length === 0) return <NoReports />

  return (
    <>
      <ul className="space-y-3">
        {reports.map((report) => <li key={report.id}><ReportCard report={report} /></li>)}
      </ul>
      {failure && <p role="alert" className="mt-4 text-danger">{failure}</p>}
      {request.page + 1 < totalPages || failure ? (
        <Button variant="secondary" className="mt-4 w-full" disabled={loading}
          onClick={() => load(failure ? request.page : request.page + 1)}>
          {loading ? 'Loading…' : failure ? 'Try again' : 'Show older reports'}
        </Button>
      ) : null}
    </>
  )
}

function ReportCard({ report }: { report: MyReport }) {
  return (
    <Card>
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
        <h3 className="font-semibold">{report.category}</h3>
        <StatusBadge status={report.status} closureReason={report.closureReason} />
      </div>
      <p className="mt-2 break-words whitespace-pre-line text-muted">{report.description}</p>
      <div className="mt-3 flex flex-wrap gap-2">
        {report.photoIds.map((id, index) => (
          <ReportPhoto key={id} id={id} label={`photo ${index + 1} of ${report.category.toLowerCase()}`} />
        ))}
      </div>
      <p className="mt-3 text-caption text-muted">
        Reported on <time dateTime={report.createdAt}>{formatDate(report.createdAt)}</time>
      </p>
    </Card>
  )
}

function NoReports() {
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
