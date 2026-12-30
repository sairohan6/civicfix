import type { ReactNode } from 'react'
import { Card } from './Card'

interface Props {
  title: string
  children: ReactNode
  action?: ReactNode
}

export function EmptyState({ title, children, action }: Props) {
  return (
    <Card>
      <h3 className="text-heading">{title}</h3>
      <div className="mt-1 text-muted">{children}</div>
      {action && <div className="mt-5">{action}</div>}
    </Card>
  )
}
