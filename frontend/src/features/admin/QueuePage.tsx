import { useCallback, useRef } from 'react'
import { Link, useSearchParams } from 'react-router'
import { getDepartments, getQueue, type QueueItem } from '../../api/admin'
import { getCategories } from '../../api/reports'
import { useLoaded } from '../../api/useLoaded'
import { useSession } from '../../auth/session'
import { CategoryMark } from '../../components/CategoryMark'
import { EmptyState, LoadFailure } from '../../components/EmptyState'
import { count, formatDate, fromNow } from '../../components/formatDate'
import { isWaiting } from '../../components/isWaiting'
import { PageHeader } from '../../components/PageHeader'
import { Pager } from '../../components/Pager'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'
import { useWide } from '../../components/useWide'
import { AdminTabs } from './AdminTabs'
import { FailedFixHint } from './FailedFixHint'
import { FarRepairWarning } from './FarRepairWarning'
import { IssuePanel } from './IssueWorkspace'
import { PriorityLine } from './Priority'
import { readChoice, toQuery } from './queueChoice'
import { QueueFilters } from './QueueFilters'

/** The server stops counting here: with a million issues, an exact number takes a second and helps nobody. */
const maxCounted = 10_000

/** The list, and on wide screens the chosen issue beside it. */
export function QueuePage() {
  const { user } = useSession()
  const isSuper = user?.role === 'SUPER_ADMIN'
  const wide = useWide()
  const [params, setParams] = useSearchParams()
  const choice = readChoice(params)
  const opened = wide ? Number(params.get('issue')) || null : null
  const list = useRef<HTMLDivElement>(null)

  // Opening an issue changes the address too, but must not load the list again.
  const key = JSON.stringify(toQuery(choice))
  const load = useCallback((signal: AbortSignal) => getQueue(JSON.parse(key) as ReturnType<typeof toQuery>, signal), [key])
  const { data: queue, failure, reload } = useLoaded(load)
  const { data: departments } = useLoaded(getDepartments)
  const { data: categories } = useLoaded(getCategories)

  function change(name: string, value: string) {
    const next = new URLSearchParams(params)
    if (name !== 'page') next.delete('page') // A different list starts at its first page.
    if (value) next.set(name, value)
    else next.delete(name)
    setParams(next, { replace: true })
  }

  function addressOf(id: number) {
    if (!wide) return `/admin/issues/${id}`
    const next = new URLSearchParams(params)
    next.set('issue', String(id))
    return `/admin?${next}`
  }

  function close() {
    const row = list.current?.querySelector<HTMLElement>(`a[data-issue="${opened}"]`)
    change('issue', '')
    row?.focus()
  }

  const filtered = Boolean(choice.q || choice.department || choice.category || choice.severity || choice.overdue)
  return (
    <div className={opened ? 'lg:grid lg:h-dvh lg:grid-cols-[minmax(0,1fr)_minmax(0,31rem)]' : ''}>
      <div ref={list} className={`px-5 py-6 lg:px-8 lg:py-8 ${opened ? 'lg:overflow-y-auto' : 'mx-auto max-w-6xl'}`}>
        <AdminTabs />
        <PageHeader title="Work queue" />
        <div className="mt-4">
          <QueueFilters choice={choice} categories={categories ?? []} departments={isSuper ? departments ?? [] : []} onChange={change}
            onReset={() => setParams({ ...(choice.view !== 'decide' && { show: choice.view }), ...(choice.q && { q: choice.q }) }, { replace: true })} />
        </div>
        <div className="mt-4">
          {failure ? <LoadFailure title="The queue did not load" message={failure} onRetry={reload} />
            : !queue ? <CardListSkeleton label="Loading the queue" />
            : queue.items.length === 0 ? (
              <EmptyState title="Nothing here">
                <p>
                  {filtered ? 'No issue matches the search and filters. Clear some of them, or look under “All”.'
                    : choice.view === 'decide' ? 'New reports will appear here for you to review.'
                    : 'No issue has this status right now.'}
                </p>
              </EmptyState>
            ) : (
              <>
                <p role="status" className="mb-2 text-caption text-muted">{queue.totalItems > maxCounted ? `More than ${maxCounted.toLocaleString('en-IN')} issues. Use the filters to find yours.` : count(queue.totalItems, 'issue', 'issues')}</p>
                <ul className="@container divide-y divide-line overflow-hidden rounded-xl border border-line bg-surface">
                  {queue.items.map((item) => (
                    <li key={item.issue.id} className={item.issue.id === opened ? 'bg-primary-tint' : ''}>
                      <Row item={item} to={addressOf(item.issue.id)} opened={item.issue.id === opened}
                        department={isSuper ? departments?.find((d) => d.id === item.issue.departmentId)?.name : undefined} />
                    </li>
                  ))}
                </ul>
                <Pager page={choice.page} totalPages={queue.totalPages} onPage={(page) => change('page', String(page))} />
              </>
            )}
        </div>
      </div>
      {opened && <IssuePanel key={opened} id={opened} onClose={close} onChanged={reload} />}
    </div>
  )
}

function Row({ item: { issue, reporters, worker, mayBeFailedFixOf, newReportsNearby, escalationLevel, repairLocation }, to, opened, department }: {
  item: QueueItem
  to: string
  opened: boolean
  department?: string
}) {
  return (
    <div className="p-4">
      <div className="flex gap-4">
        <CategoryMark name={issue.category} className="hidden @md:grid" />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1">
            <h2 className="font-sans font-semibold">
              <Link to={to} data-issue={issue.id} aria-current={opened || undefined} className="inline-flex min-h-11 items-center text-primary underline">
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
              {issue.overdue ? 'Overdue since' : 'Due'} {formatDate(issue.dueAt)} ({fromNow(issue.dueAt)})
              {escalationLevel === 2 && ' · the super admin was told'}
            </p>
          )}
        </div>
      </div>
      <FailedFixHint mayBeFailedFixOf={mayBeFailedFixOf} newReportsNearby={newReportsNearby} />
      <FarRepairWarning location={repairLocation} />
    </div>
  )
}
