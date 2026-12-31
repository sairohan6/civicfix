import { ArrowRight } from 'lucide-react'
import { useCallback, useState } from 'react'
import { useParams } from 'react-router'
import { getTimeline, type TimelineEntry } from '../../api/admin'
import { getPublicIssue, type PublicDetails } from '../../api/issues'
import { toProblem } from '../../api/problem'
import { getMyReportsOf, type MyReport } from '../../api/reports'
import { useLoaded } from '../../api/useLoaded'
import type { FixToJudge } from '../../api/verification'
import type { PhotoSource } from '../../api/usePhoto'
import { isAdmin, useSession } from '../../auth/session'
import { ButtonLink } from '../../components/Button'
import { Card } from '../../components/Card'
import { LoadFailure } from '../../components/EmptyState'
import { formatDate, formatDateTime } from '../../components/formatDate'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'
import { Timeline, type TimelineStep } from '../../components/Timeline'
import { NotFoundPage } from '../errors/ErrorPages'
import { PlaceMap } from '../map/PlaceMap'
import { FixQuestion } from '../report/FixQuestion'
import { BeforeAfter } from './BeforeAfter'
import { nextStep } from './nextStep'

interface Known {
  /** Null if the issue is not public, for example because it was rejected. */
  open: PublicDetails | null
  /** Empty for people who did not report it. */
  mine: MyReport[]
  history: TimelineEntry[] | null
}

/** One request may say "not found" or "not yours" while the other still answers. */
async function ifAllowed<T>(request: Promise<T>): Promise<T | null> {
  try {
    return await request
  } catch (error) {
    const { status } = toProblem(error)
    if (status === 404 || status === 403) return null
    throw error
  }
}

async function loadIssue(id: number, signedIn: boolean, signal: AbortSignal): Promise<Known> {
  const [open, mine] = await Promise.all([
    ifAllowed(getPublicIssue(id, signal)),
    signedIn ? ifAllowed(getMyReportsOf(id, signal)) : null,
  ])
  return { open, mine: mine ?? [], history: mine ? await getTimeline(id, signal) : null }
}

/** One issue for everyone. Its reporters also see their own report, the notes and the question about the repair. */
export function IssuePage() {
  const id = Number(useParams().id)
  const { user, status } = useSession()
  const signedIn = status === 'signedIn'
  const load = useCallback((signal: AbortSignal) => loadIssue(id, signedIn, signal), [id, signedIn])
  const { data, failure, reload } = useLoaded(load)

  if (!Number.isInteger(id) || (data && !data.open && data.mine.length === 0)) {
    return <NotFoundPage>There is no public issue with this number. It may have been rejected or merged into another one.</NotFoundPage>
  }
  return (
    <Page width="wide">
      {failure ? <LoadFailure title="The issue did not load" message={failure} onRetry={reload} />
        : data ? <Issue id={id} known={data} manage={isAdmin(user)} reload={reload} />
        : <CardListSkeleton label="Loading the issue" />}
    </Page>
  )
}

function Issue({ id, known: { open, mine, history }, manage, reload }: { id: number; known: Known; manage: boolean; reload: () => void }) {
  const [fix, setFix] = useState<FixToJudge | null>(null)
  const facts = open?.issue ?? mine[0]
  const { category, status, closureReason, latitude, longitude } = facts
  const reported = mine.length > 0
  const next = nextStep(status, closureReason)

  const approved = open?.issue.photos ?? []
  const own = mine.flatMap((report) => report.photoIds)
  const before: PhotoSource[] = [
    ...own.map((photo) => ({ id: photo })),
    ...approved.filter((p) => !p.afterRepair && !own.includes(p.id)).map((p) => ({ id: p.id, isPublic: true })),
  ]
  const after: PhotoSource[] = status === 'RESOLVED' && fix
    ? fix.afterPhotoIds.map((photo) => ({ id: photo }))
    : approved.filter((p) => p.afterRepair).map((p) => ({ id: p.id, isPublic: true }))

  const steps: TimelineStep[] = history
    ? history.map((entry) => ({ status: entry.from === entry.to ? null : entry.to, note: entry.note, at: entry.at }))
    : (open?.steps ?? []).map((step) => ({ ...step, note: null }))

  return (
    <>
      <PageHeader title={`${category} #${id}`} back={reported ? { to: '/', label: 'My reports' } : { to: '/map', label: 'Map' }}
        actions={manage && <ButtonLink to={`/admin/issues/${id}`} variant="secondary">Open in the workspace</ButtonLink>}>
        <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1">
          <StatusBadge status={status} closureReason={closureReason} />
          {open && <span>Reported on {formatDate(open.issue.reportedAt)}</span>}
        </div>
      </PageHeader>

      <div className="mt-6 grid items-start gap-5 lg:grid-cols-[minmax(0,1fr)_22rem]">
        <div className="space-y-5">
          <Card>
            <h2 className="sr-only">Photos</h2>
            <BeforeAfter before={before} after={after}
              noAfter={status === 'RESOLVED' || status === 'CLOSED' ? 'No approved photo' : 'Added when the work is done'} />
          </Card>
          {status === 'RESOLVED' && reported && <FixQuestion issueId={id} onLoaded={setFix} onAnswered={reload} />}
          {mine.map((report) => (
            <Card key={report.id}>
              <h2 className="text-heading">Your report</h2>
              <p className="mt-2 break-words whitespace-pre-line">{report.description}</p>
              <p className="mt-2 text-caption text-muted">
                Sent {formatDateTime(report.createdAt)}. Only you and the team can read this text.
              </p>
            </Card>
          ))}
          <Card>
            <h2 className="mb-4 text-heading">What has happened</h2>
            <Timeline steps={steps} closureReason={closureReason} />
          </Card>
        </div>
        <div className="space-y-5">
          <section aria-labelledby="next" className="rounded-xl bg-primary-tint p-5">
            <h2 id="next" className="flex items-center gap-2 text-caption font-semibold text-primary">
              <ArrowRight className="size-4" aria-hidden="true" />What happens next
            </h2>
            <p className="mt-2 font-sign text-heading">{next.title}</p>
            <p className="mt-1">{next.text}</p>
          </section>
          <Card>
            <h2 className="mb-3 text-heading">Place</h2>
            <PlaceMap latitude={latitude} longitude={longitude} label={category} />
            {!reported && <p className="mt-2 text-caption text-muted">Approximate, to about 11 m.</p>}
          </Card>
        </div>
      </div>
    </>
  )
}
