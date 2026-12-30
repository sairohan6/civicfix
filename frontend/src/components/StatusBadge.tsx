import type { ClosureReason, IssueStatus } from '../api/reports'

type Look = [label: string, colours: string]

const open: Record<Exclude<IssueStatus, 'CLOSED'>, Look> = {
  REPORTED: ['Reported', 'bg-reported-tint text-reported'],
  UNDER_REVIEW: ['Under review', 'bg-review-tint text-review'],
  ASSIGNED: ['Assigned', 'bg-assigned-tint text-assigned'],
  IN_PROGRESS: ['In progress', 'bg-progress-tint text-progress'],
  RESOLVED: ['Awaiting confirmation', 'bg-resolved-tint text-resolved'],
  REJECTED: ['Rejected', 'bg-rejected-tint text-rejected'],
}

/** An unverified closure must never look like a verified one, so each reason has its own look. */
const closed: Record<ClosureReason, Look> = {
  CITIZEN_VERIFIED: ['Closed, verified', 'bg-verified-tint text-verified'],
  UNVERIFIED: ['Closed, not verified', 'bg-unverified-tint text-unverified'],
  MERGED: ['Merged', 'bg-merged-tint text-merged'],
}

export function StatusBadge({ status, closureReason }: { status: IssueStatus; closureReason: ClosureReason | null }) {
  const [label, colours] = status === 'CLOSED' ? closed[closureReason ?? 'UNVERIFIED'] : open[status]
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-full border border-current/25 px-2.5 py-0.5 text-caption font-semibold whitespace-nowrap ${colours}`}>
      <span className="size-2 rounded-full bg-current" aria-hidden="true" />
      {label}
    </span>
  )
}
