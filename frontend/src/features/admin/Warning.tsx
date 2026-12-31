import { TriangleAlert } from 'lucide-react'
import type { ReactNode } from 'react'

/** Something an admin should look at. It never blocks anything. */
export function Warning({ children }: { children: ReactNode }) {
  return (
    <div className="mt-3 flex items-start gap-2 rounded-lg bg-danger-tint px-3 py-2">
      <TriangleAlert className="mt-0.5 size-5 shrink-0 text-danger" aria-hidden="true" />
      <p>{children}</p>
    </div>
  )
}
