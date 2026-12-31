import type { PrioritySignal, PriorityView } from '../../api/admin'

const names: Record<PrioritySignal, string> = {
  SEVERITY: 'Severity', SAFETY: 'Safety risk', REPORTERS: 'People', AGE: 'Waiting time',
}

/** One line for the queue: the score and what it is made of. */
export function PriorityLine({ priority }: { priority: PriorityView }) {
  return (
    <p className="mt-1">
      <span className="font-semibold">Priority {Math.round(priority.score)}</span>
      <span className="text-caption text-muted">
        {' = '}{priority.parts.map(({ signal, points }) => `${names[signal]} ${points.toFixed(1)}`).join(' + ')}
      </span>
    </p>
  )
}

/** The same reasons with the most each one can give, for the issue page. */
export function PriorityParts({ priority }: { priority: PriorityView }) {
  return (
    <ul className="mt-3 space-y-3">
      {priority.parts.map(({ signal, points, max }) => (
        <li key={signal}>
          <div className="flex justify-between gap-3 text-caption">
            <span className="font-semibold">{names[signal]}</span>
            <span className="text-muted">{points.toFixed(1)} of {max}</span>
          </div>
          <div aria-hidden="true" className="mt-1 h-2 overflow-hidden rounded-full bg-line">
            <div className="h-full rounded-full bg-primary" style={{ width: `${(points / max) * 100}%` }} />
          </div>
        </li>
      ))}
    </ul>
  )
}
