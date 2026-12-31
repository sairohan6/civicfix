import { CircleCheckBig, CircleDashed, CircleDot, CircleX, Eye, GitMerge, Hammer, UserCheck, Users, type LucideIcon } from 'lucide-react'
import type { ClosureReason, IssueStatus } from '../api/reports'

interface Look {
  label: string
  colours: string
  icon: LucideIcon
}

const open: Record<Exclude<IssueStatus, 'CLOSED'>, Look> = {
  REPORTED: { label: 'Reported', colours: 'bg-reported-tint text-reported', icon: CircleDot },
  UNDER_REVIEW: { label: 'Under review', colours: 'bg-review-tint text-review', icon: Eye },
  ASSIGNED: { label: 'Assigned', colours: 'bg-assigned-tint text-assigned', icon: UserCheck },
  IN_PROGRESS: { label: 'In progress', colours: 'bg-progress-tint text-progress', icon: Hammer },
  RESOLVED: { label: 'Awaiting confirmation', colours: 'bg-resolved-tint text-resolved', icon: Users },
  REJECTED: { label: 'Rejected', colours: 'bg-rejected-tint text-rejected', icon: CircleX },
}

/** An unverified closure must never look like a verified one, so each reason has its own look. */
const closed: Record<ClosureReason, Look> = {
  CITIZEN_VERIFIED: { label: 'Closed, verified', colours: 'bg-verified-tint text-verified', icon: CircleCheckBig },
  UNVERIFIED: { label: 'Closed, not verified', colours: 'bg-unverified-tint text-unverified border-dashed border-current', icon: CircleDashed },
  MERGED: { label: 'Merged', colours: 'bg-merged-tint text-merged border-current/40', icon: GitMerge },
}

export function StatusBadge({ status, closureReason }: { status: IssueStatus; closureReason: ClosureReason | null }) {
  const { label, colours, icon: Icon } = status === 'CLOSED' ? closed[closureReason ?? 'UNVERIFIED'] : open[status]
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-md border border-transparent px-2 py-0.5 text-caption font-semibold whitespace-nowrap ${colours}`}>
      <Icon className="size-4 shrink-0" aria-hidden="true" />
      {label}
    </span>
  )
}
