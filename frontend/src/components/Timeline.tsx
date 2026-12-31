import type { TimelineEntry } from '../api/admin'
import type { ClosureReason } from '../api/reports'
import { formatDateTime } from './formatDate'
import { StatusBadge } from './StatusBadge'

/** Oldest first. A step that did not change the status shows only its note. */
export function Timeline({ entries, closureReason }: { entries: TimelineEntry[]; closureReason: ClosureReason | null }) {
  return (
    <ol className="space-y-4 border-l-2 border-line pl-4">
      {entries.map((entry, index) => (
        <li key={index}>
          {entry.from !== entry.to && <StatusBadge status={entry.to} closureReason={closureReason} />}
          {entry.note && <p className="mt-1 break-words whitespace-pre-line">{entry.note}</p>}
          <p className="mt-0.5 text-caption text-muted"><time dateTime={entry.at}>{formatDateTime(entry.at)}</time></p>
        </li>
      ))}
    </ol>
  )
}
