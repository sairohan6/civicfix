import { Bell } from 'lucide-react'
import { useCallback, useState } from 'react'
import { Link, useOutletContext } from 'react-router'
import { getNotifications, markAllRead, markRead, type Notification } from '../../api/notifications'
import { toProblem } from '../../api/problem'
import { useLoaded } from '../../api/useLoaded'
import type { LayoutContext } from '../../components/AppLayout'
import { Button } from '../../components/Button'
import { EmptyState, LoadFailure } from '../../components/EmptyState'
import { formatDateTime, fromNow } from '../../components/formatDate'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { Pager } from '../../components/Pager'
import { CardListSkeleton } from '../../components/Skeleton'
import { useToast } from '../../components/toast'

/** The page that a notification is about. */
function target({ type, issueId }: Notification) {
  if (type === 'ISSUE_ALERT') return `/admin/issues/${issueId}`
  if (type === 'TASK_ASSIGNED') return `/tasks/${issueId}`
  if (type === 'TASK_REMOVED') return '/tasks'
  return issueId ? `/issues/${issueId}` : '/'
}

export function NotificationsPage() {
  const { refreshUnread } = useOutletContext<LayoutContext>()
  const showToast = useToast()
  const [page, setPage] = useState(0)
  const [busy, setBusy] = useState(false)
  const load = useCallback((signal: AbortSignal) => getNotifications(page, signal), [page])
  const { data, failure, reload } = useLoaded(load)

  async function readAll() {
    setBusy(true)
    try {
      await markAllRead()
      reload()
      refreshUnread()
    } catch (error) {
      showToast(toProblem(error).message, 'error')
    }
    setBusy(false)
  }

  function open(notification: Notification) {
    // The page opens either way. If this fails, the message simply stays unread.
    if (!notification.read) markRead(notification.id).then(refreshUnread, () => {})
  }

  return (
    <Page>
      <PageHeader title="Notifications" actions={data?.items.some((n) => !n.read) && (
        <Button variant="secondary" disabled={busy} onClick={() => void readAll()}>Mark all as read</Button>
      )} />
      <div className="mt-5">
        {failure ? (
          <LoadFailure title="Your notifications did not load" message={failure} onRetry={reload} />
        ) : !data ? (
          <CardListSkeleton label="Loading your notifications" />
        ) : data.items.length === 0 ? (
          <EmptyState title="No notifications yet" icon={Bell}>
            <p>When something happens to a report or issue that concerns you, it will appear here.</p>
          </EmptyState>
        ) : (
          <ul className="divide-y divide-line overflow-hidden rounded-xl border border-line bg-surface">
            {data.items.map((notification) => (
              <li key={notification.id}>
                <Link to={target(notification)} onClick={() => open(notification)}
                  className={`flex items-start gap-3 px-5 py-4 -outline-offset-4 hover:bg-canvas ${notification.read ? '' : 'bg-primary-tint'}`}>
                  <span aria-hidden="true" className={`mt-2 size-2.5 shrink-0 rounded-full ${notification.read ? '' : 'bg-primary'}`} />
                  <span className="min-w-0">
                    <span className={`block break-words ${notification.read ? '' : 'font-semibold'}`}>
                      {!notification.read && <span className="sr-only">Unread: </span>}
                      {notification.message}
                    </span>
                    <span className="text-caption text-muted">{fromNow(notification.createdAt)}, {formatDateTime(notification.createdAt)}</span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        )}
        {data && !failure && <Pager page={page} totalPages={data.totalPages} onPage={setPage} labels={['Newer', 'Older']} />}
      </div>
    </Page>
  )
}
