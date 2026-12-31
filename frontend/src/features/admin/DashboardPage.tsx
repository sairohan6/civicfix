import type { ReactNode } from 'react'
import { getSummary, type CountedGroup, type Summary } from '../../api/analytics'
import { useLoaded } from '../../api/useLoaded'
import { useSession } from '../../auth/session'
import { Card } from '../../components/Card'
import { LoadFailure } from '../../components/EmptyState'
import { formatNumber as number } from '../../components/formatDate'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'
import { AdminTabs } from './AdminTabs'
import { WeekCharts } from './WeekCharts'

export function DashboardPage() {
  const { user } = useSession()
  const { data: summary, failure, reload } = useLoaded(getSummary)
  const own = user?.role === 'DEPT_ADMIN' && summary?.departments[0]?.name
  return (
    <Page width="wide">
      <AdminTabs />
      <PageHeader title="Dashboard">
        <p>{own ? `Only ${own}, since the first report.` : 'All departments, since the first report.'}</p>
      </PageHeader>
      <div className="mt-5">
        {failure ? <LoadFailure title="The dashboard did not load" message={failure} onRetry={reload} />
          : summary ? <Numbers summary={summary} />
          : <CardListSkeleton label="Loading the dashboard" />}
      </div>
    </Page>
  )
}

function Numbers({ summary: { totals, verifiedRate, medianHours, minimumSample, categories, departments, weeks } }: { summary: Summary }) {
  const closed = totals.verified + totals.unverified
  const decided = totals.open + totals.awaiting + closed + totals.rejected
  return (
    <div className="space-y-5">
      <Rate rate={verifiedRate} verified={totals.verified} unverified={totals.unverified} minimumSample={minimumSample} />
      <dl className="grid gap-px overflow-hidden rounded-xl border border-line bg-line sm:grid-cols-2 lg:grid-cols-4">
        <Tile label="Open" value={number(totals.open)}>
          Not counting {number(totals.awaiting)} already repaired and waiting for the reporters.
        </Tile>
        <Tile label="Overdue" value={number(totals.overdue)} alert={totals.overdue > 0}>
          Open issues that are past their deadline.
        </Tile>
        <Tile label="Median time to a confirmed repair" value={medianHours === null ? null : duration(medianHours)}>
          {medianHours === null
            ? `This needs ${minimumSample} confirmed repairs, and there ${totals.verified === 1 ? 'is' : 'are'} ${totals.verified}.`
            : 'From the first report. Half of the confirmed repairs were faster, half slower.'}
        </Tile>
        <Tile label="Rejected" value={number(totals.rejected)}>
          {decided >= minimumSample ? `${Math.round((totals.rejected / decided) * 100)}% of all issues. ` : ''}
          A high share can mean spam, or real problems turned away.
        </Tile>
      </dl>
      <WeekCharts weeks={weeks} />
      <div className={`grid items-start gap-5 ${departments.length > 1 ? 'lg:grid-cols-2' : ''}`}>
        <Groups title="By category" groups={categories} />
        {departments.length > 1 && <Groups title="By department" groups={departments} />}
      </div>
    </div>
  )
}

/** The number the project is about, with what it is made of. */
function Rate({ rate, verified, unverified, minimumSample }: { rate: number | null; verified: number; unverified: number; minimumSample: number }) {
  const closed = verified + unverified
  return (
    <section aria-labelledby="rate" className="rounded-xl bg-deep p-5 text-on-deep sm:p-6 lg:grid lg:grid-cols-[18rem_minmax(0,1fr)] lg:items-center lg:gap-8">
      <div>
        <h2 id="rate" className="text-heading">Verified resolution rate</h2>
        <p className={rate === null ? 'mt-1 font-sign text-heading text-on-deep-muted' : 'mt-1 font-sign text-display'}>
          {rate === null ? 'Not enough data yet' : `${Math.round(rate * 100)}%`}
        </p>
      </div>
      <div className="mt-3 lg:mt-0">
        {closed > 0 && (
          <div aria-hidden="true" className="mb-3 flex h-3 gap-0.5 overflow-hidden rounded-full">
            <div className="bg-on-deep" style={{ flexGrow: verified }} />
            <div className="bg-deep-line" style={{ flexGrow: unverified }} />
          </div>
        )}
        <p className="text-on-deep-muted">
          {number(verified)} confirmed by the reporters. {number(unverified)} closed without enough answers, which do not
          count as solved.
          {rate === null && ` This needs ${minimumSample} closed issues, and there ${closed === 1 ? 'is' : 'are'} ${closed}.`}
        </p>
      </div>
    </section>
  )
}

/** A null value means that a number would mislead. */
function Tile({ label, value, alert, children }: { label: string; value: string | null; alert?: boolean; children: ReactNode }) {
  return (
    <div className="bg-surface p-5">
      <dt className="font-semibold">{label}</dt>
      <dd>
        {value === null
          ? <span className="mt-1 block font-sign text-heading text-muted">Not enough data yet</span>
          : <span className={`mt-1 block font-sign text-title ${alert ? 'text-danger' : ''}`}>{value}</span>}
        <span className="mt-1 block text-caption text-muted">{children}</span>
      </dd>
    </div>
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
              <span className="whitespace-nowrap">{number(counts.open)} open</span>
            </div>
            <div aria-hidden="true" className="mt-1 h-2">
              <div className="h-full rounded-r bg-primary" style={{ width: `${(counts.open / most) * 100}%` }} />
            </div>
            <p className="mt-1 text-caption text-muted">
              <span className={counts.overdue > 0 ? 'font-semibold text-danger' : ''}>{number(counts.overdue)} overdue</span>
              {` · ${number(counts.awaiting)} awaiting confirmation · ${number(counts.verified)} closed, verified · ${number(counts.unverified)} closed, not verified · ${number(counts.rejected)} rejected`}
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
