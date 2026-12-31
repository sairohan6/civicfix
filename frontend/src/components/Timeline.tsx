import type { ClosureReason, IssueStatus } from '../api/reports'
import { formatDateTime } from './formatDate'
import { StatusBadge } from './StatusBadge'

export interface TimelineStep {
  /** Null for a note that did not change the status. */
  status: IssueStatus | null
  note: string | null
  at: string
}

/** Oldest first, joined by a road line. */
export function Timeline({ steps, closureReason }: { steps: TimelineStep[]; closureReason: ClosureReason | null }) {
  return (
    <ol>
      {steps.map(({ status, note, at }, index) => {
        const last = index === steps.length - 1
        return (
          <li key={index} className="relative pb-6 pl-8 last:pb-0">
            {!last && <span aria-hidden="true" className="absolute top-4 bottom-[-0.5rem] left-[0.4375rem] border-l-2 border-dashed border-control" />}
            <span aria-hidden="true" className={`absolute top-1.5 left-0 size-4 rounded-full border-3 ${last ? 'border-primary bg-primary' : 'border-control bg-surface'}`} />
            {status && <StatusBadge status={status} closureReason={closureReason} />}
            {note && <p className="mt-1 break-words whitespace-pre-line">{note}</p>}
            <p className="mt-0.5 text-caption text-muted"><time dateTime={at}>{formatDateTime(at)}</time></p>
          </li>
        )
      })}
    </ol>
  )
}
