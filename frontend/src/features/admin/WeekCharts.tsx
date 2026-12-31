import { useState } from 'react'
import type { Week } from '../../api/analytics'
import { Card } from '../../components/Card'
import { formatNumber } from '../../components/formatDate'

type Measure = 'reported' | 'verified' | 'unverified'

/** One small chart each. Green and brown bars in one chart look the same to some colour-blind people. */
const measures: { key: Measure; title: string; colour: string }[] = [
  { key: 'reported', title: 'Reported', colour: 'bg-primary' },
  { key: 'verified', title: 'Closed, verified', colour: 'bg-verified' },
  { key: 'unverified', title: 'Closed, not verified', colour: 'bg-unverified' },
]

const day = (week: Week) => new Date(`${week.start}T00:00:00Z`).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', timeZone: 'UTC' })

export function WeekCharts({ weeks }: { weeks: Week[] }) {
  // One scale for all three, so that their heights can be compared.
  const most = Math.max(1, ...weeks.flatMap((week) => measures.map(({ key }) => week[key])))
  const [at, setAt] = useState(weeks.length - 1)
  const chosen = weeks[Math.min(at, weeks.length - 1)]
  if (!chosen) return null
  return (
    <Card>
      <h2 className="text-heading">The last {weeks.length} weeks</h2>
      <p className="text-caption text-muted">
        Week of {day(chosen)}{at === weeks.length - 1 && ', not over yet'}. Point at a bar to see another week.
      </p>
      <div className="mt-4 grid gap-6 sm:grid-cols-3" onPointerLeave={() => setAt(weeks.length - 1)}>
        {measures.map(({ key, title, colour }) => (
          <figure key={key}>
            <figcaption>
              <span className="block text-caption font-semibold">{title}</span>
              <span className="block font-sign text-title">{formatNumber(chosen[key])}</span>
            </figcaption>
            <div aria-hidden="true" className="mt-2 flex h-24 items-stretch border-b border-control">
              {weeks.map((week, index) => (
                <div key={week.start} onPointerEnter={() => setAt(index)} className={`flex flex-1 items-end px-px ${index === at ? 'bg-canvas' : ''}`}>
                  <div className={`w-full rounded-t ${colour} ${index === at ? '' : 'opacity-60'}`} style={{ height: `${(week[key] / most) * 100}%` }} />
                </div>
              ))}
            </div>
            <div aria-hidden="true" className="mt-1 flex justify-between text-caption text-muted">
              <span>{day(weeks[0])}</span><span>{day(weeks[weeks.length - 1])}</span>
            </div>
          </figure>
        ))}
      </div>
      <details className="mt-3">
        <summary className="inline-flex min-h-11 items-center font-semibold text-primary underline">Show as a table</summary>
        <div className="overflow-x-auto">
          <table className="w-full text-caption">
            <thead>
              <tr className="border-b border-control text-left">
                <th scope="col" className="py-2 pr-3">Week of</th>
                {measures.map(({ key, title }) => <th key={key} scope="col" className="py-2 pl-3 text-right">{title}</th>)}
              </tr>
            </thead>
            <tbody>
              {weeks.map((week) => (
                <tr key={week.start} className="border-b border-line">
                  <th scope="row" className="py-2 pr-3 text-left font-normal whitespace-nowrap">{day(week)}</th>
                  {measures.map(({ key }) => <td key={key} className="py-2 pl-3 text-right tabular-nums">{formatNumber(week[key])}</td>)}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </Card>
  )
}
