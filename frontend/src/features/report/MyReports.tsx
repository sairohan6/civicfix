import { ChevronRight, Users } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { toProblem } from '../../api/problem'
import { getMyReports, type MyReport } from '../../api/reports'
import { usePhoto } from '../../api/usePhoto'
import { Button } from '../../components/Button'
import { CategoryMark } from '../../components/CategoryMark'
import { EmptyState, LoadFailure } from '../../components/EmptyState'
import { formatDate } from '../../components/formatDate'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'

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
    return (
      <div className="mt-6">
        {failure
          ? <LoadFailure title="Your reports did not load" message={failure} onRetry={() => load(0)} />
          : <CardListSkeleton label="Loading your reports" />}
      </div>
    )
  }

  if (reports.length === 0) return <div className="mt-6"><NoReports /></div>

  const toCheck = reports.filter((report) => report.status === 'RESOLVED')
  const others = reports.filter((report) => report.status !== 'RESOLVED')
  return (
    <>
      {toCheck.length > 0 && (
        <section aria-labelledby="to-check" className="mt-6 rounded-xl border-2 border-resolved bg-resolved-tint p-3 sm:p-5">
          <h2 id="to-check" className="flex items-center gap-2 text-heading"><Users className="size-6 shrink-0 text-resolved" aria-hidden="true" />Is it fixed? You decide</h2>
          <p className="mt-1">The team says {toCheck.length === 1 ? 'this is' : 'these are'} repaired. Look at the photos and answer.</p>
          <List reports={toCheck} />
        </section>
      )}
      {others.length > 0 && (
        <section aria-labelledby="my-reports" className="mt-8">
          <h2 id="my-reports" className="text-heading">My reports</h2>
          <List reports={others} />
        </section>
      )}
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

function List({ reports }: { reports: MyReport[] }) {
  return (
    <ul className="mt-3 divide-y divide-line overflow-hidden rounded-xl border border-line bg-surface">
      {reports.map((report) => <li key={report.id}><Row report={report} /></li>)}
    </ul>
  )
}

function Row({ report }: { report: MyReport }) {
  return (
    <Link to={`/issues/${report.issueId}`} className="flex items-center gap-3 p-3 -outline-offset-3 sm:gap-4 sm:p-4 hover:bg-canvas">
      {report.photoIds.length > 0 ? <Thumbnail id={report.photoIds[0]} /> : <CategoryMark name={report.category} className="size-16" />}
      <span className="min-w-0 flex-1">
        <span className="flex flex-wrap items-center gap-x-3 gap-y-1">
          <span className="font-semibold">{report.category}</span>
          <StatusBadge status={report.status} closureReason={report.closureReason} />
        </span>
        <span className="mt-1 line-clamp-1 break-all text-muted">{report.description}</span>
        <span className="block text-caption text-muted">{formatDate(report.createdAt)}</span>
      </span>
      <ChevronRight className="size-5 shrink-0 text-muted max-sm:hidden" aria-hidden="true" />
    </Link>
  )
}

function Thumbnail({ id }: { id: number }) {
  const box = useRef<HTMLSpanElement>(null)
  const { url } = usePhoto({ id }, box)
  return (
    <span ref={box} className="size-16 shrink-0 overflow-hidden rounded-lg border border-line bg-canvas">
      {url && <img src={url} alt="" loading="lazy" className="size-full object-cover" />}
    </span>
  )
}

function NoReports() {
  return (
    <EmptyState title="You have not reported anything yet">
      <p>Your reports will be listed here with their current status. This is what happens to each one:</p>
      <ol className="mt-4 list-decimal space-y-1 pl-5 text-ink">
        <li>You add a photo and mark the place on a map.</li>
        <li>The team reviews it, and a worker repairs it.</li>
        <li>You compare before and after, and confirm or dispute the repair.</li>
      </ol>
    </EmptyState>
  )
}
