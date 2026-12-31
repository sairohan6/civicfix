import { Inbox, TriangleAlert, type LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { Button } from './Button'

interface Props {
  title: string
  children: ReactNode
  action?: ReactNode
  icon?: LucideIcon
}

export function EmptyState({ title, children, action, icon: Icon = Inbox }: Props) {
  return (
    <div className="rounded-xl border border-dashed border-control bg-surface p-6 sm:p-8">
      <Icon className="size-8 text-primary" aria-hidden="true" />
      <h2 className="mt-3 text-heading">{title}</h2>
      <div className="mt-1 max-w-prose text-muted">{children}</div>
      {action && <div className="mt-5">{action}</div>}
    </div>
  )
}

/** Something did not load. Says why and offers another try. */
export function LoadFailure({ title, message, onRetry }: { title: string; message: string; onRetry: () => void }) {
  return (
    <EmptyState title={title} icon={TriangleAlert} action={<Button variant="secondary" onClick={onRetry}>Try again</Button>}>
      <p role="alert">{message}</p>
    </EmptyState>
  )
}
