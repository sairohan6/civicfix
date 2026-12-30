import type { ReactNode } from 'react'

/** The page's one h1, which also names the browser tab. */
export function PageHeader({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <header>
      <title>{`${title} | CivicFix`}</title>
      <h1 className="text-title break-words">{title}</h1>
      {children && <div className="mt-1 text-muted">{children}</div>}
    </header>
  )
}
