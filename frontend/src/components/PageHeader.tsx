import { ArrowLeft } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router'

interface Props {
  title: string
  back?: { to: string; label: string }
  /** Beside the title on wide screens, below it on phones. */
  actions?: ReactNode
  children?: ReactNode
}

/** The page's one h1, which also names the browser tab. */
export function PageHeader({ title, back, actions, children }: Props) {
  return (
    <header>
      <title>{`${title} | CivicFix`}</title>
      {back && (
        <Link to={back.to} className="-ml-1 mb-1 inline-flex min-h-11 items-center gap-1.5 pr-2 font-semibold text-primary hover:underline">
          <ArrowLeft className="size-5" aria-hidden="true" />{back.label}
        </Link>
      )}
      <div className="flex flex-wrap items-start justify-between gap-x-6 gap-y-3">
        <div className="min-w-0">
          <h1 className="text-title break-words">{title}</h1>
          {children && <div className="mt-1 text-muted">{children}</div>}
        </div>
        {actions && <div className="flex flex-wrap gap-3">{actions}</div>}
      </div>
    </header>
  )
}
