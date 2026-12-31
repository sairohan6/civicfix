import { Navigation } from 'lucide-react'
import { Link } from 'react-router'
import type { StaffIssue } from '../../api/admin'
import { getTasks } from '../../api/tasks'
import { useLoaded } from '../../api/useLoaded'
import { buttonStyles } from '../../components/buttonStyles'
import { CategoryMark } from '../../components/CategoryMark'
import { directionsTo } from '../../components/directions'
import { EmptyState, LoadFailure } from '../../components/EmptyState'
import { formatDateTime, fromNow } from '../../components/formatDate'
import { ButtonLink } from '../../components/Button'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { severities } from '../../components/severity'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'

export function TasksPage() {
  const { data: tasks, failure, reload } = useLoaded(getTasks)
  const overdue = tasks?.filter((task) => task.overdue).length ?? 0
  return (
    <Page>
      <PageHeader title="My tasks">
        <p>
          {tasks && tasks.length > 0 ? `${tasks.length} open` : 'The nearest deadline comes first.'}
          {overdue > 0 && <span className="font-semibold text-danger">, {overdue} overdue</span>}
        </p>
      </PageHeader>
      <div className="mt-5">
        {failure ? <LoadFailure title="Your tasks did not load" message={failure} onRetry={reload} />
          : !tasks ? <CardListSkeleton label="Loading your tasks" />
          : tasks.length === 0 ? (
            <EmptyState title="No tasks right now">
              <p>When an admin gives you an issue, it will appear here and in your notifications.</p>
            </EmptyState>
          ) : (
            <ul className="space-y-3">{tasks.map((task) => <li key={task.id}><Task task={task} /></li>)}</ul>
          )}
      </div>
    </Page>
  )
}

function Task({ task }: { task: StaffIssue }) {
  const started = task.status === 'IN_PROGRESS'
  return (
    <article className={`rounded-xl border bg-surface p-4 ${task.overdue ? 'border-danger' : 'border-line'}`}>
      <div className="flex gap-4">
        <CategoryMark name={task.category} />
        <div className="min-w-0 flex-1">
          <h2 className="font-sans font-semibold">
            <Link to={`/tasks/${task.id}`} className="inline-flex min-h-11 items-center text-primary underline">{task.category} #{task.id}</Link>
          </h2>
          <StatusBadge status={task.status} closureReason={null} />
          <p className={`mt-2 ${task.overdue ? 'font-semibold text-danger' : ''}`}>
            {task.overdue ? 'Overdue since' : 'Due'} {fromNow(task.dueAt)}
            <span className="block text-caption font-normal text-muted">{formatDateTime(task.dueAt)}</span>
          </p>
          <p className="text-caption text-muted">
            Severity {severities.find((s) => s.value === task.severity)?.label}
            {task.reopenCount > 0 && ' · an earlier repair was not accepted'}
          </p>
        </div>
      </div>
      <div className="mt-4 grid grid-cols-2 gap-3">
        <Directions task={task} />
        <ButtonLink to={`/tasks/${task.id}`} className="px-3" aria-label={`${started ? 'Finish' : 'Open'} ${task.category} #${task.id}`}>{started ? 'Finish' : 'Open'}</ButtonLink>
      </div>
    </article>
  )
}

export function Directions({ task }: { task: StaffIssue }) {
  return (
    <a href={directionsTo(task)} target="_blank" rel="noreferrer" className={buttonStyles('secondary', 'px-3')}
      aria-label={`Directions to ${task.category} #${task.id}, opens Google Maps`}>
      <Navigation className="size-5 shrink-0" aria-hidden="true" />Directions
    </a>
  )
}
