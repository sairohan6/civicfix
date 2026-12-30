import type { ReactNode } from 'react'
import { FieldGroup } from '../../components/FieldShell'
import { formatDate } from '../../components/formatDate'
import { StatusBadge } from '../../components/StatusBadge'
import type { Choice, Nearby } from './useNearby'

interface Props {
  nearby: Nearby
  error?: string
  onChoose: () => void
}

/** Suggests, never decides: nothing is selected until the citizen chooses. */
export function NearbyChoice({ nearby, error, onChoose }: Props) {
  if (nearby.issues.length === 0) return null
  return (
    <FieldGroup id="nearby" label="Is it one of these?" error={error}
      hint="These open problems are close to your pin. Joining one adds your report to it, and you will see its progress.">
      <div className="mt-3 space-y-3">
        {nearby.issues.map((issue) => (
          <Option key={issue.id} value={issue.id} nearby={nearby} onChoose={onChoose} disabled={issue.reportedByMe}
            title={issue.reportedByMe ? 'You have already reported this one' : 'Yes, it is this problem'}>
            <span className="mt-1.5 flex flex-wrap items-center gap-2">
              <StatusBadge status={issue.status} closureReason={null} />
              <span className="text-caption text-muted">
                {issue.distanceM < 1 ? 'At your pin' : `${issue.distanceM} m away`} · {issue.reporters === 1 ? '1 person' : `${issue.reporters} people`} · since {formatDate(issue.reportedAt)}
              </span>
            </span>
          </Option>
        ))}
        <Option value="different" nearby={nearby} onChoose={onChoose} title="No, mine is a different problem" />
      </div>
    </FieldGroup>
  )
}

interface OptionProps extends Omit<Props, 'error'> {
  value: Exclude<Choice, null>
  title: string
  disabled?: boolean
  children?: ReactNode
}

function Option({ value, title, nearby, onChoose, disabled, children }: OptionProps) {
  return (
    <label className="flex min-h-12 items-start gap-3 rounded-lg border border-control bg-surface p-3 has-checked:border-primary has-checked:bg-primary-tint has-disabled:border-line has-disabled:bg-canvas">
      <input type="radio" name="nearby" className="mt-0.5 size-5 shrink-0 accent-primary" disabled={disabled}
        checked={nearby.choice === value} onChange={() => { nearby.choose(value); onChoose() }} />
      <span>
        <span className="block font-semibold">{title}</span>
        {children}
      </span>
    </label>
  )
}
