import { ChartColumn, Users } from 'lucide-react'
import { useCallback } from 'react'
import { Link, useSearchParams } from 'react-router'
import { getDepartments, getQueue, type QueueItem } from '../../api/admin'
import { useLoaded } from '../../api/useLoaded'
import { useSession } from '../../auth/session'
import { Button, ButtonLink } from '../../components/Button'
import { Card } from '../../components/Card'
import { EmptyState } from '../../components/EmptyState'
import { formatDate } from '../../components/formatDate'
import { Select } from '../../components/Input'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'
import { isWaiting } from '../../components/isWaiting'
import { StatusBadge } from '../../components/StatusBadge'
import { FailedFixHint } from './FailedFixHint'
import { FarRepairWarning } from './FarRepairWarning'
import { PriorityLine } from './Priority'

const filters = {
  decide: { label: 'Needs a decision', statuses: 'REPORTED,UNDER_REVIEW' },
  working: { label: 'With a worker', statuses: 'ASSIGNED,IN_PROGRESS' },
  finished: { label: 'Finished or rejected', statuses: 'RESOLVED,CLOSED,REJECTED' },
  all: { label: 'All', statuses: undefined },
}
type Filter = keyof typeof filters

export function QueuePage() {
  const { user } = useSession()
  const isSuper = user?.role === 'SUPER_ADMIN'
  // In the address, so that going back from an issue returns to the same list.
  const [params, setParams] = useSearchParams()
  const show = params.get('show') ?? ''
  const filter: Filter = show in filters ? (show as Filter) : 'decide'
  const department = params.get('department') ?? ''
  const page = Math.max(0, Number(params.get('page')) || 0)

  const load = useCallback(
    (signal: AbortSignal) =>
      getQueue({ status: filters[filter].statuses, departmentId: department || undefined, page }, signal),
    [filter, department, page],
  )
  const { data: queue, failure, reload } = useLoaded(load)
  const { data: departments } = useLoaded(getDepartments)

  function change(name: string, value: string) {
    const next = new URLSearchParams(params)
    if (name !== 'page') next.delete('page') // A different list starts at its first page.
    if (value) next.set(name, value)
    else next.delete(name)
    setParams(next, { replace: true })
  }

  return (
    <div className="mx-auto max-w-5xl px-5 py-6 lg:px-10 lg:py-10">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <PageHeader title="Work queue"><p>The highest priority comes first.</p></PageHeader>
        <div className="flex flex-wrap gap-3">
          <ButtonLink to="/admin/dashboard" variant="secondary"><ChartColumn className="size-5" aria-hidden="true" />Dashboard</ButtonLink>
          <ButtonLink to="/admin/staff" variant="secondary"><Users className="size-5" aria-hidden="true" />Staff</ButtonLink>
        </div>
      </div>
      <div className="mt-5 grid gap-4 sm:grid-cols-2">
        <Select label="Show" value={filter} onChange={(event) => change('show', event.target.value)}>
          {Object.entries(filters).map(([key, { label }]) => <option key={key} value={key}>{label}</option>)}
        </Select>
        {isSuper && (
          <Select label="Department" value={department} onChange={(event) => change('department', event.target.value)}>
            <option value="">All departments</option>
            {departments?.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
          </Select>
        )}
      </div>
      <div className="mt-6">
        {failure ? (
          <EmptyState title="The queue did not load" action={<Button variant="secondary" onClick={reload}>Try again</Button>}>
            <p role="alert">{failure}</p>
          </EmptyState>
        ) : !queue ? (
          <CardListSkeleton label="Loading the queue" />
        ) : queue.items.length === 0 ? (
          <EmptyState title="Nothing here">
            <p>
              {filter === 'decide'
                ? 'New reports will appear here for you to review.'
                : 'No issue matches this choice. Try “All”.'}
            </p>
          </EmptyState>
        ) : (
          <>
            <p role="status" className="mb-3 text-muted">{queue.totalItems} {queue.totalItems === 1 ? 'issue' : 'issues'}</p>
            <ul className="space-y-3">
              {queue.items.map((item) => (
                <li key={item.issue.id}>
                  <QueueCard item={item}
                    department={isSuper ? departments?.find((d) => d.id === item.issue.departmentId)?.name : undefined} />
                </li>
              ))}
            </ul>
          </>
        )}
        {queue && !failure && (page > 0 || page + 1 < queue.totalPages) && (
          <nav aria-label="Pages" className="mt-4 flex items-center justify-between gap-3">
            <Button variant="secondary" disabled={page === 0} onClick={() => change('page', String(page - 1))}>Previous</Button>
            <span className="text-caption text-muted">Page {page + 1} of {Math.max(1, queue.totalPages)}</span>
            <Button variant="secondary" disabled={page + 1 >= queue.totalPages} onClick={() => change('page', String(page + 1))}>Next</Button>
          </nav>
        )}
      </div>
    </div>
  )
}

function QueueCard({ item: { issue, reporters, worker, mayBeFailedFixOf, newReportsNearby, escalationLevel, repairLocation }, department }: { item: QueueItem; department?: string }) {
  return (
    <Card>
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
        <h2 className="font-semibold">
          <Link to={`/admin/issues/${issue.id}`} className="inline-block py-2.5 text-primary underline">
            {issue.category} #{issue.id}
          </Link>
        </h2>
        <StatusBadge status={issue.status} closureReason={issue.closureReason} />
      </div>
      {issue.priority && <PriorityLine priority={issue.priority} />}
      <p className="mt-1 text-caption text-muted">
        {[
          department,
          reporters === 1 ? '1 person' : `${reporters} people`,
          `reported ${formatDate(issue.createdAt)}`,
          worker && `with ${worker}`,
          issue.reopenCount > 0 && (issue.reopenCount === 1 ? 'reopened once' : `reopened ${issue.reopenCount} times`),
        ].filter(Boolean).join(' · ')}
      </p>
      {isWaiting(issue.status) && (
        <p className={`mt-1 text-caption ${issue.overdue ? 'font-semibold text-danger' : 'text-muted'}`}>
          {issue.overdue ? 'Overdue since' : 'Due'} {formatDate(issue.dueAt)}
          {escalationLevel === 2 && ' · the super admin was told'}
        </p>
      )}
      <FailedFixHint mayBeFailedFixOf={mayBeFailedFixOf} newReportsNearby={newReportsNearby} />
      <FarRepairWarning location={repairLocation} />
    </Card>
  )
}
