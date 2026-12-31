import { Link } from 'react-router'
import { getTasks } from '../../api/tasks'
import { useLoaded } from '../../api/useLoaded'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { EmptyState } from '../../components/EmptyState'
import { formatDateTime } from '../../components/formatDate'
import { PageHeader } from '../../components/PageHeader'
import { severities } from '../../components/severity'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'

export function TasksPage() {
  const { data: tasks, failure, reload } = useLoaded(getTasks)
  return (
    <div className="mx-auto max-w-3xl px-5 py-6 lg:px-10 lg:py-10">
      <PageHeader title="My tasks"><p>The nearest deadline comes first.</p></PageHeader>
      <div className="mt-5">
        {failure ? (
          <EmptyState title="Your tasks did not load" action={<Button variant="secondary" onClick={reload}>Try again</Button>}>
            <p role="alert">{failure}</p>
          </EmptyState>
        ) : !tasks ? (
          <CardListSkeleton label="Loading your tasks" />
        ) : tasks.length === 0 ? (
          <EmptyState title="No tasks right now">
            <p>When an admin gives you an issue, it will appear here. Reload the page to check for new ones.</p>
          </EmptyState>
        ) : (
          <ul className="space-y-3">
            {tasks.map((task) => (
              <li key={task.id}>
                <Card>
                  <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
                    <h2 className="font-semibold">
                      <Link to={`/tasks/${task.id}`} className="inline-block py-2.5 text-primary underline">
                        {task.category} #{task.id}
                      </Link>
                    </h2>
                    <StatusBadge status={task.status} closureReason={null} />
                  </div>
                  <p className="text-caption text-muted">
                    Severity {severities.find((s) => s.value === task.severity)?.label}
                    {task.reopenCount > 0 && ' · an earlier repair was not accepted'}
                  </p>
                  <p className={`mt-1 text-caption ${task.overdue ? 'font-semibold text-danger' : 'text-muted'}`}>
                    {task.overdue ? 'Overdue since' : 'Due'} {formatDateTime(task.dueAt)}
                  </p>
                </Card>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}
