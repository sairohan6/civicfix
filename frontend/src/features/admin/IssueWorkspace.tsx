import { ChevronDown, Maximize2, X } from 'lucide-react'
import { useCallback, useEffect, useRef, useState, type FormEvent, type KeyboardEvent, type ReactNode } from 'react'
import { Link, useParams } from 'react-router'
import {
  approvePhotos, assignIssue, getDepartments, getIssue, mergeIssue, rejectIssue, reviewIssue, transferIssue, type IssueDetails,
} from '../../api/admin'
import { toProblem } from '../../api/problem'
import { useLoaded } from '../../api/useLoaded'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { Disputes } from '../report/Disputes'
import { LoadFailure } from '../../components/EmptyState'
import { FieldGroup } from '../../components/FieldShell'
import { formatDate, formatDateTime } from '../../components/formatDate'
import { Select, TextArea } from '../../components/Input'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { isWaiting } from '../../components/isWaiting'
import { severities } from '../../components/severity'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'
import { Timeline } from '../../components/Timeline'
import { useToast } from '../../components/toast'
import { BeforeAfter } from '../issue/BeforeAfter'
import { PlaceMap } from '../map/PlaceMap'
import { ReportPhoto } from '../report/ReportPhoto'
import { FailedFixHint } from './FailedFixHint'
import { FarRepairWarning } from './FarRepairWarning'
import { PriorityParts } from './Priority'

/** The whole issue as a page of its own. */
export function IssueWorkspacePage() {
  const id = Number(useParams().id)
  return (
    <Page width="wide">
      <Loaded id={id} />
    </Page>
  )
}

/** The same beside the list. Escape closes it. */
export function IssuePanel({ id, onClose, onChanged }: { id: number; onClose: () => void; onChanged: () => void }) {
  const panel = useRef<HTMLElement>(null)
  useEffect(() => panel.current?.focus(), [])

  function escape(event: KeyboardEvent) {
    // An open photo closes first, with the same key.
    if (event.key === 'Escape' && !document.querySelector('dialog[open]')) onClose()
  }

  return (
    <aside ref={panel} tabIndex={-1} aria-label={`Issue #${id}`} onKeyDown={escape}
      className="border-l border-line bg-canvas px-5 pb-8 outline-none motion-safe:animate-panel lg:h-dvh lg:overflow-y-auto">
      <div className="sticky top-0 z-10 -mx-5 flex items-center justify-between border-b border-line bg-surface px-3 py-1">
        <Link to={`/admin/issues/${id}`} className="inline-flex min-h-11 items-center gap-2 rounded-lg px-2 font-semibold text-primary hover:underline">
          <Maximize2 className="size-4" aria-hidden="true" />Open as a page
        </Link>
        <button type="button" aria-label="Close the issue" onClick={onClose} className="grid size-11 place-items-center rounded-lg text-muted hover:bg-canvas">
          <X className="size-5" aria-hidden="true" />
        </button>
      </div>
      <div className="pt-5"><Loaded id={id} narrow onChanged={onChanged} /></div>
    </aside>
  )
}

function Loaded({ id, narrow = false, onChanged }: { id: number; narrow?: boolean; onChanged?: () => void }) {
  const load = useCallback((signal: AbortSignal) => getIssue(id, signal), [id])
  const { data, failure, reload } = useLoaded(load)
  // After following a link to another issue, the old one is still here until the new one arrives.
  const details = data?.issue.id === id ? data : null
  if (failure) return <LoadFailure title="The issue did not load" message={failure} onRetry={reload} />
  if (!details) return <CardListSkeleton label="Loading the issue" />
  return (
    // A new version starts the forms again, so nobody submits choices made about an older one.
    <Issue key={`${id}.${details.issue.version}`} details={details} narrow={narrow} reload={() => { reload(); onChanged?.() }} />
  )
}

function Issue({ details, narrow, reload }: { details: IssueDetails; narrow: boolean; reload: () => void }) {
  const { issue, actions, reports, reporters, worker, timeline, afterPhotos, votes, disputes } = details
  const photos = [...reports.flatMap((report) => report.photos), ...afterPhotos]
  const [approved, setApproved] = useState(() => new Set(photos.filter((p) => p.approved).map((p) => p.id)))
  const canReview = actions.includes('REVIEW')

  function toggle(photoId: number) {
    setApproved((before) => {
      const next = new Set(before)
      if (!next.delete(photoId)) next.add(photoId)
      return next
    })
  }

  return (
    <>
      {narrow
        ? <h2 className="text-heading">{issue.category} #{issue.id}</h2>
        : <PageHeader title={`${issue.category} #${issue.id}`} back={{ to: '/admin', label: 'Work queue' }} />}
      <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-2">
        <StatusBadge status={issue.status} closureReason={issue.closureReason} />
        {isWaiting(issue.status) && (
          <span className={issue.overdue ? 'font-semibold text-danger' : 'text-muted'}>
            {issue.overdue ? 'Overdue since' : 'Due'} {formatDateTime(issue.dueAt)}
          </span>
        )}
        {worker && <span className="text-muted">With {worker}</span>}
      </div>
      <FailedFixHint mayBeFailedFixOf={details.mayBeFailedFixOf} newReportsNearby={details.newReportsNearby} />
      <FarRepairWarning location={details.repairLocation} />
      {issue.mergedIntoId && (
        <p className="mt-3">
          The reports are now in <Link to={`/admin/issues/${issue.mergedIntoId}`} className="inline-block py-2.5 font-semibold text-primary underline">issue #{issue.mergedIntoId}</Link>.
        </p>
      )}

      <div className={`mt-5 grid items-start gap-5 ${narrow ? '' : 'lg:grid-cols-[minmax(0,1fr)_24rem]'}`}>
        <div className="space-y-5">
          {afterPhotos.length > 0 && (
            <Card>
              <h2 className="mb-3 text-heading">Before and after</h2>
              <BeforeAfter before={reports.flatMap((report) => report.photos.map(({ id }) => ({ id })))} noBefore="No photo of a report"
                after={afterPhotos.map(({ id }) => ({ id }))} noAfter="No photo" />
              <ul className="mt-2">
                {afterPhotos.map((photo, index) => (
                  <li key={photo.id}>
                    <Approval approved={approved.has(photo.id)} onToggle={() => toggle(photo.id)} label={`photo ${index + 1} of the repair`} />
                  </li>
                ))}
              </ul>
              {votes && (
                <p className="mt-3 text-muted">
                  {votes.confirmed} of {votes.voters} {votes.voters === 1 ? 'person has' : 'people have'} confirmed it. It
                  closes as not verified on {formatDateTime(votes.closesAt)}, unless more than half confirm or someone disputes it.
                </p>
              )}
            </Card>
          )}
          <Disputes disputes={disputes} />
          {reports.length > 0 && (
            <Card>
              <h2 className="text-heading">
                {reports.length === 1 ? '1 report' : `${reports.length} reports`} from {reporters === 1 ? '1 person' : `${reporters} people`}
              </h2>
              <ul className="mt-3 divide-y divide-line">
                {reports.map((report) => (
                  <li key={report.id} className="py-4 first:pt-0 last:pb-0">
                    <p className="break-words whitespace-pre-line">{report.description}</p>
                    <p className="mt-1 text-caption text-muted">{formatDateTime(report.createdAt)}</p>
                    <ul className="mt-2 flex flex-wrap gap-4">
                      {report.photos.map((photo, index) => (
                        <li key={photo.id}>
                          <ReportPhoto id={photo.id} label={`photo ${index + 1} of the report from ${formatDateTime(report.createdAt)}`} />
                          <Approval approved={approved.has(photo.id)} onToggle={() => toggle(photo.id)}
                            label={`photo ${index + 1} of the report from ${formatDateTime(report.createdAt)}`} />
                        </li>
                      ))}
                    </ul>
                  </li>
                ))}
              </ul>
            </Card>
          )}
          <Card>
            <h2 className="mb-3 text-heading">Place</h2>
            <PlaceMap latitude={issue.latitude} longitude={issue.longitude} label={issue.category} />
          </Card>
          <Card>
            <h2 className="mb-4 text-heading">What has happened</h2>
            <Timeline closureReason={issue.closureReason}
              steps={timeline.map(({ from, to, note, at }) => ({ status: from === to ? null : to, note, at }))} />
          </Card>
        </div>

        {/* On phones and in the panel, what there is to do comes before the background. */}
        <div className={`space-y-5 ${narrow ? 'order-first' : 'order-first lg:order-none'}`}>
          {canReview && <Review details={details} approved={approved} photoCount={photos.length} reload={reload} />}
          {actions.includes('ASSIGN') && <Assign details={details} reload={reload} />}
          {actions.includes('MERGE') && <Merge details={details} reload={reload} />}
          {actions.includes('TRANSFER') && <Transfer details={details} reload={reload} />}
          {actions.includes('REJECT') && <Reject details={details} reload={reload} />}
          {actions.length === 0 && (
            <Card>
              <h2 className="text-heading">{issue.status === 'RESOLVED' ? 'Waiting for the reporters' : 'This issue is closed'}</h2>
              <p className="mt-1 text-muted">
                {issue.status === 'RESOLVED'
                  ? 'Only the people who reported it can confirm or dispute the repair.'
                  : 'Closed issues never reopen. A new report at this place starts a new issue.'}
              </p>
            </Card>
          )}
          {issue.priority && (
            <Card>
              <h2 className="text-heading">Priority {Math.round(issue.priority.score)} of 100</h2>
              <PriorityParts priority={issue.priority} />
              {issue.status === 'REPORTED' && (
                <p className="mt-3 text-caption text-muted">Severity 2 is assumed until someone reviews the issue.</p>
              )}
            </Card>
          )}
          {details.escalations.length > 0 && (
            <Card>
              <h2 className="text-heading">Escalated</h2>
              <ul className="mt-2 space-y-2">
                {details.escalations.map(({ level, reason, at }) => (
                  <li key={`${level}${reason}${at}`}>
                    {reason === 'REOPENED' ? 'Repairs kept failing' : level === 1 ? 'Overdue' : 'Twice the time allowed'}:
                    {level === 1 ? ' the department admin' : ' the super admin'} was told.
                    <span className="block text-caption text-muted">{formatDateTime(at)}</span>
                  </li>
                ))}
              </ul>
            </Card>
          )}
          {!canReview && photos.length > 0 && (
            <ActionCard title="Photos" button="Save approvals" done="The approvals were saved." reload={reload}
              submit={() => approvePhotos(issue, [...approved])}>
              {() => <ApprovalNote approved={approved.size} total={photos.length} />}
            </ActionCard>
          )}
        </div>
      </div>
    </>
  )
}

function Approval({ label, approved, onToggle }: { label: string; approved: boolean; onToggle: () => void }) {
  return (
    <label className="flex min-h-11 items-center gap-2 text-caption font-semibold">
      <input type="checkbox" className="size-5 accent-primary" checked={approved} onChange={onToggle} />
      Approve <span className="sr-only">{label}</span>
    </label>
  )
}

function ApprovalNote({ approved, total }: { approved: number; total: number }) {
  return (
    <p className="mt-3 text-caption text-muted">
      {approved} of {total} photos approved. Approved photos appear on the public map, so leave out any with faces or
      number plates.
    </p>
  )
}

interface ActionProps {
  details: IssueDetails
  reload: () => void
}

/** One admin action: what it sends, what it says afterwards and how it explains a refusal. */
function ActionCard({ title, main = false, submit, button, done, field, reload, children }: {
  title: string
  /** The likely next step is open and gets the strong colour. */
  main?: boolean
  submit: () => Promise<void>
  button: string
  done: string
  /** The request field whose error the children show. */
  field?: string
  reload: () => void
  children: (error: string | undefined, errors: Record<string, string>) => ReactNode
}) {
  const showToast = useToast()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<{ message: string; field?: string; fields: Record<string, string> } | null>(null)

  async function send(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await submit()
      showToast(done)
      reload()
    } catch (caught) {
      const { message, status, fields } = toProblem(caught)
      setError({ message, field: field ? fields[field] : undefined, fields })
      if (status === 409) {
        // The screen is outdated. The reload replaces this card, so the reason goes into a toast.
        showToast(message, 'error')
        reload()
      }
    }
    setBusy(false)
  }

  return (
    <Fold title={title} open={main}>
      <form noValidate onSubmit={send}>
        {children(error?.field, error?.fields ?? {})}
        {error && Object.keys(error.fields).length === 0 && <p role="alert" className="mt-3 font-semibold text-danger">{error.message}</p>}
        <Button type="submit" variant={main ? 'primary' : 'secondary'} className="mt-4 w-full" disabled={busy}>
          {busy ? 'Saving…' : button}
        </Button>
      </form>
    </Fold>
  )
}

/** Only one action is open at a time, which keeps the likely next step in view. */
function Fold({ title, open = false, children }: { title: string; open?: boolean; children: ReactNode }) {
  return (
    <details name="action" open={open} className="group rounded-xl border border-line bg-surface">
      <summary className="flex min-h-13 items-center justify-between gap-3 rounded-xl px-5 py-2">
        <h2 className="text-heading">{title}</h2>
        <ChevronDown className="size-5 text-muted group-open:rotate-180" aria-hidden="true" />
      </summary>
      <div className="px-5 pt-1 pb-5">{children}</div>
    </details>
  )
}

function Review({ details: { issue }, approved, photoCount, reload }: ActionProps & { approved: Set<number>; photoCount: number }) {
  const [severity, setSeverity] = useState(issue.severity)
  const button = { REPORTED: 'Accept for review', REJECTED: 'Review it again' }[issue.status as string] ?? 'Save changes'
  return (
    <ActionCard title="Review" main={issue.status !== 'UNDER_REVIEW'} button={button} done="The review was saved." reload={reload} field="severity"
      submit={() => reviewIssue(issue, severity, [...approved])}>
      {(error) => (
        <>
          <Select label="How serious is it?" value={severity} error={error} onChange={(event) => setSeverity(Number(event.target.value))}>
            {severities.map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
          </Select>
          <ApprovalNote approved={approved.size} total={photoCount} />
        </>
      )}
    </ActionCard>
  )
}

function Assign({ details: { issue, workers, worker }, reload }: ActionProps) {
  const [workerId, setWorkerId] = useState('')
  if (workers.length === 0) {
    return (
      <Fold title="Assign" open>
        <p className="text-muted">This department has no worker yet.</p>
        <Link to="/admin/staff" className="inline-block py-2.5 font-semibold text-primary underline">Add a worker</Link>
      </Fold>
    )
  }
  return (
    <ActionCard title="Assign" main={!worker} button={worker ? 'Give to this worker' : 'Assign'} done="The worker was assigned."
      reload={reload} field="workerId" submit={() => assignIssue(issue, workerId ? Number(workerId) : null)}>
      {(error) => (
        <Select label="Worker" value={workerId} error={error} hint={worker ? `Now with ${worker}.` : undefined}
          onChange={(event) => setWorkerId(event.target.value)}>
          <option value="" disabled>Choose a worker</option>
          {workers.map(({ id, fullName, activeTasks }) => (
            <option key={id} value={id}>{fullName} ({activeTasks} {activeTasks === 1 ? 'task' : 'tasks'})</option>
          ))}
        </Select>
      )}
    </ActionCard>
  )
}

function Merge({ details: { issue, mergeTargets }, reload }: ActionProps) {
  const [target, setTarget] = useState<number | null>(null)
  if (mergeTargets.length === 0) {
    return (
      <Fold title="Merge">
        <p className="text-muted">You manage no other open issue within 100 m, so there is nothing to merge with.</p>
      </Fold>
    )
  }
  return (
    <ActionCard title="Merge" button={target ? `Merge into #${target}` : 'Merge'} done="The issues were merged." reload={reload}
      field="targetIssueId" submit={() => mergeIssue(issue, target)}>
      {(error) => (
        <FieldGroup id="merge" label="Which issue is the same problem?" error={error}
          hint={`All reports move there, and #${issue.id} closes. This cannot be undone.`}>
          <div className="mt-3 space-y-3">
            {mergeTargets.map((other) => (
              <label key={other.id} className="flex min-h-12 items-start gap-3 rounded-lg border border-control p-3 has-checked:border-primary has-checked:bg-primary-tint">
                <input type="radio" name="merge" className="mt-0.5 size-5 shrink-0 accent-primary" checked={target === other.id}
                  onChange={() => setTarget(other.id)} />
                <span>
                  <span className="block font-semibold">{other.category} #{other.id}</span>
                  <span className="mt-1.5 flex flex-wrap items-center gap-2">
                    <StatusBadge status={other.status} closureReason={null} />
                    <span className="text-caption text-muted">
                      {other.distanceM} m away · {other.reporters === 1 ? '1 person' : `${other.reporters} people`} · since {formatDate(other.createdAt)}
                    </span>
                  </span>
                </span>
              </label>
            ))}
          </div>
        </FieldGroup>
      )}
    </ActionCard>
  )
}

function Reject({ details: { issue }, reload }: ActionProps) {
  const [reason, setReason] = useState('')
  return (
    <ActionCard title="Reject" button="Reject" done="The issue was rejected." reload={reload} field="reason"
      submit={() => rejectIssue(issue, reason)}>
      {(error) => (
        <TextArea label="Reason" rows={3} maxLength={500} value={reason} error={error}
          hint="The people who reported it will read this." onChange={(event) => setReason(event.target.value)} />
      )}
    </ActionCard>
  )
}

function Transfer({ details: { issue }, reload }: ActionProps) {
  const { data: departments } = useLoaded(getDepartments)
  const [department, setDepartment] = useState('')
  const [reason, setReason] = useState('')
  return (
    <ActionCard title="Move to another department" button="Move" done="The issue was moved." reload={reload} field="departmentId"
      submit={() => transferIssue(issue, department ? Number(department) : null, reason)}>
      {(error, errors) => (
        <div className="space-y-4">
          <Select label="Department" value={department} error={error} onChange={(event) => setDepartment(event.target.value)}
            hint="They start with a new review. The deadline stays, and a worker loses the task.">
            <option value="" disabled>Choose a department</option>
            {departments?.filter(({ id }) => id !== issue.departmentId).map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
          </Select>
          <TextArea label="Why?" rows={3} maxLength={500} value={reason} error={errors.reason}
            hint="The people who reported it will read this." onChange={(event) => setReason(event.target.value)} />
        </div>
      )}
    </ActionCard>
  )
}
