import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { getSummary, type CountedGroup, type Summary } from '../../api/analytics'
import { useLoaded } from '../../api/useLoaded'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { EmptyState } from '../../components/EmptyState'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'

const number = (value: number) => value.toLocaleString('en-IN')

export function DashboardPage() {
  const { user } = useSession()
  const { data: summary, failure, reload } = useLoaded(getSummary)
  const own = user?.role === 'DEPT_ADMIN' && summary?.departments[0]?.name
  return (
    <div className="mx-auto max-w-5xl px-5 py-6 lg:px-10 lg:py-10">
      <Link to="/admin" className="inline-block py-2.5 font-semibold text-primary underline">Back to the queue</Link>
      <PageHeader title="Dashboard">
        <p>{own ? `Only ${own}, since the first report.` : 'All departments, since the first report.'}</p>
      </PageHeader>
      <div className="mt-5">
        {failure ? (
          <EmptyState title="The dashboard did not load" action={<Button variant="secondary" onClick={reload}>Try again</Button>}>
            <p role="alert">{failure}</p>
          </EmptyState>
        ) : summary ? (
          <Numbers summary={summary} />
        ) : (
          <CardListSkeleton label="Loading the dashboard" />
        )}
      </div>
    </div>
  )
}

function Numbers({ summary: { totals, verifiedRate, medianHours, minimumSample, categories, departments } }: { summary: Summary }) {
  const closed = totals.verified + totals.unverified
  return (
    <div className="space-y-5">
      <dl className="grid gap-4 sm:grid-cols-2">
        <Tile label="Open" value={number(totals.open)}>
          Not counting {number(totals.awaiting)} already repaired and waiting for the reporters.
        </Tile>
        <Tile label="Overdue" value={number(totals.overdue)} alert={totals.overdue > 0}>
          Open issues that are past their deadline.
        </Tile>
        <Tile label="Verified resolution rate" value={verifiedRate === null ? null : `${Math.round(verifiedRate * 100)}%`}>
          {number(totals.verified)} confirmed by the reporters. {number(totals.unverified)} closed without enough
          answers, which do not count as solved.
          {verifiedRate === null && ` This needs ${minimumSample} closed issues, and there ${closed === 1 ? 'is' : 'are'} ${closed}.`}
        </Tile>
        <Tile label="Median time to a confirmed repair" value={medianHours === null ? null : duration(medianHours)}>
          {medianHours === null
            ? `This needs ${minimumSample} confirmed repairs, and there ${totals.verified === 1 ? 'is' : 'are'} ${totals.verified}.`
            : 'From the first report. Half of the confirmed repairs were faster, half slower.'}
        </Tile>
      </dl>
      <Groups title="By category" groups={categories} />
      {departments.length > 1 && <Groups title="By department" groups={departments} />}
    </div>
  )
}

/** A null value means that a number would mislead. */
function Tile({ label, value, alert, children }: { label: string; value: string | null; alert?: boolean; children: ReactNode }) {
  return (
    <Card>
      <dt className="font-semibold">{label}</dt>
      <dd>
        {value === null
          ? <span className="mt-1 block text-heading text-muted">Not enough data yet</span>
          : <span className={`mt-1 block text-title ${alert ? 'text-danger' : ''}`}>{value}</span>}
        <span className="mt-1 block text-caption text-muted">{children}</span>
      </dd>
    </Card>
  )
}

/** The bar compares open issues; every number is also written out. */
function Groups({ title, groups }: { title: string; groups: CountedGroup[] }) {
  const most = Math.max(1, ...groups.map((group) => group.counts.open))
  return (
    <Card>
      <h2 className="text-heading">{title}</h2>
      <p className="text-caption text-muted">The bars show open issues.</p>
      <ul className="mt-4 space-y-4">
        {groups.map(({ id, name, counts }) => (
          <li key={id}>
            <div className="flex items-baseline justify-between gap-3">
              <span className="font-semibold">{name}</span>
              <span>{number(counts.open)} open</span>
            </div>
            <div aria-hidden="true" className="mt-1 h-2">
              <div className="h-full rounded-r bg-primary" style={{ width: `${(counts.open / most) * 100}%` }} />
            </div>
            <p className="mt-1 text-caption text-muted">
              <span className={counts.overdue > 0 ? 'font-semibold text-danger' : ''}>{number(counts.overdue)} overdue</span>
              {` · ${number(counts.awaiting)} awaiting confirmation · ${number(counts.verified)} closed, verified · ${number(counts.unverified)} closed, not verified`}
            </p>
          </li>
        ))}
      </ul>
    </Card>
  )
}

function duration(hours: number) {
  if (hours < 1) return 'Under 1 hour'
  const [value, unit] = hours < 48 ? [Math.round(hours), 'hour'] : [Math.round(hours / 24), 'day']
  return `${value} ${unit}${value === 1 ? '' : 's'}`
}
