import type { ReactNode } from 'react'
import type { NearbyIssue } from '../../api/issues'
import { Button } from '../../components/Button'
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
            <Facts issue={issue} />
          </Option>
        ))}
        <Option value="different" nearby={nearby} onChoose={onChoose} title="No, mine is a different problem" />
      </div>
    </FieldGroup>
  )
}

/** A hint about the same spot. Nothing here has to be answered, so it is not part of the form. */
export function OtherCategories({ issues, onSwitch }: { issues: NearbyIssue[]; onSwitch: (categoryId: number) => void }) {
  if (issues.length === 0) return null
  return (
    <section aria-labelledby="other-categories" className="rounded-lg border border-line bg-canvas p-4">
      <h2 id="other-categories" className="font-semibold">Also reported at this spot</h2>
      <p className="text-caption text-muted">
        These are in other categories. If one is your problem, switch to its category to join it. Otherwise, carry on.
      </p>
      <ul className="mt-3 divide-y divide-line">
        {issues.map((issue) => (
          <li key={issue.id} className="py-3 first:pt-0 last:pb-0">
            <span className="font-semibold">{issue.category}</span>
            <Facts issue={issue} />
            {issue.reportedByMe ? (
              <p className="mt-1.5 text-caption text-muted">You have already reported this one.</p>
            ) : (
              <Button variant="secondary" className="mt-3" onClick={() => onSwitch(issue.categoryId)}>
                Switch to {issue.category}
              </Button>
            )}
          </li>
        ))}
      </ul>
    </section>
  )
}

function Facts({ issue }: { issue: NearbyIssue }) {
  return (
    <span className="mt-1.5 flex flex-wrap items-center gap-2">
      <StatusBadge status={issue.status} closureReason={null} />
      <span className="text-caption text-muted">
        {issue.distanceM < 1 ? 'At your pin' : `${issue.distanceM} m away`} · {issue.reporters === 1 ? '1 person' : `${issue.reporters} people`} · since {formatDate(issue.reportedAt)}
      </span>
    </span>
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
