import { useCallback, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { toProblem } from '../../api/problem'
import { getTask, resolveTask, startTask, type TaskDetails } from '../../api/tasks'
import { useLoaded } from '../../api/useLoaded'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { Disputes } from '../report/Disputes'
import { EmptyState } from '../../components/EmptyState'
import { formatDateTime } from '../../components/formatDate'
import { PageHeader } from '../../components/PageHeader'
import { severities } from '../../components/severity'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'
import { useToast } from '../../components/toast'
import { PlaceMap } from '../map/PlaceMap'
import { PhotoPicker } from '../report/PhotoPicker'
import type { PickedPhoto } from '../report/photos'
import { ReportPhoto } from '../report/ReportPhoto'
import { currentPlace, type Place } from '../../components/currentPlace'

export function TaskPage() {
  const id = Number(useParams().id)
  const load = useCallback((signal: AbortSignal) => getTask(id, signal), [id])
  const { data: task, failure, reload } = useLoaded(load)
  return (
    <div className="mx-auto max-w-3xl px-5 py-6 lg:px-10 lg:py-10">
      <Link to="/tasks" className="inline-block py-2.5 font-semibold text-primary underline">Back to my tasks</Link>
      {failure ? (
        <EmptyState title="The task did not load" action={<Button variant="secondary" onClick={reload}>Try again</Button>}>
          <p role="alert">{failure} It may have been given to someone else.</p>
        </EmptyState>
      ) : task ? (
        <Task task={task} reload={reload} />
      ) : (
        <CardListSkeleton label="Loading the task" />
      )}
    </div>
  )
}

function Task({ task: { issue, reports, disputes }, reload }: { task: TaskDetails; reload: () => void }) {
  return (
    <>
      <PageHeader title={`${issue.category} #${issue.id}`} />
      <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-2">
        <StatusBadge status={issue.status} closureReason={null} />
        <span className={issue.overdue ? 'font-semibold text-danger' : 'text-muted'}>
          {issue.overdue ? 'Overdue since' : 'Due'} {formatDateTime(issue.dueAt)}
        </span>
        <span className="text-muted">Severity {severities.find((s) => s.value === issue.severity)?.label}</span>
      </div>
      <div className="mt-5 space-y-5">
        <Work issue={issue} reload={reload} />
        <Disputes disputes={disputes} />
        <Card>
          <h2 className="mb-3 text-heading">Place</h2>
          <PlaceMap latitude={issue.latitude} longitude={issue.longitude} label={issue.category} />
        </Card>
        <Card>
          <h2 className="text-heading">What people reported</h2>
          <ul className="mt-3 divide-y divide-line">
            {reports.map((report) => (
              <li key={report.id} className="py-4 first:pt-0 last:pb-0">
                <p className="break-words whitespace-pre-line">{report.description}</p>
                <p className="mt-1 text-caption text-muted">{formatDateTime(report.createdAt)}</p>
                <div className="mt-2 flex flex-wrap gap-2">
                  {report.photoIds.map((id, index) => (
                    <ReportPhoto key={id} id={id} label={`photo ${index + 1} of the report from ${formatDateTime(report.createdAt)}`} />
                  ))}
                </div>
              </li>
            ))}
          </ul>
        </Card>
      </div>
    </>
  )
}

function Work({ issue, reload }: { issue: TaskDetails['issue']; reload: () => void }) {
  const navigate = useNavigate()
  const showToast = useToast()
  const [photos, setPhotos] = useState<PickedPhoto[]>([])
  const [busy, setBusy] = useState(false)
  const [photoError, setPhotoError] = useState<string | undefined>()
  const [failure, setFailure] = useState<string | null>(null)
  // Asked for when a photo is added, because by the time it is sent the worker may have left.
  const place = useRef<Promise<Place | null> | null>(null)
  const started = issue.status === 'IN_PROGRESS'

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (started && photos.length === 0) {
      setPhotoError('Add at least one photo of the finished work.')
      return
    }
    setBusy(true)
    setFailure(null)
    try {
      if (started) {
        await resolveTask(issue, photos.map((p) => p.file), await (place.current ?? null))
        showToast('Done. The people who reported it will check the repair.')
        navigate('/tasks')
        return
      }
      await startTask(issue)
      showToast('Work has started.')
      reload()
    } catch (error) {
      const { status, message, fields } = toProblem(error)
      setPhotoError(fields.photos)
      if (!fields.photos) setFailure(message)
      if (status === 409) reload()
    }
    setBusy(false)
  }

  return (
    <Card>
      <form noValidate onSubmit={submit}>
        <h2 className="text-heading">{started ? 'Finish the work' : 'Start the work'}</h2>
        {started ? (
          <div className="mt-3">
            <PhotoPicker photos={photos} label="Photos of the finished work" error={photoError}
              hint="Take 1 to 3 photos on site. The reporters see them. Avoid faces and number plates."
              onChange={(update) => {
                if (update(photos).length === 0) place.current = null
                else place.current ??= currentPlace()
                setPhotos(update)
                setPhotoError(undefined)
              }} />
            <p className="mt-3 text-caption text-muted">
              Your browser may ask for your location. It is used once, to measure how far you are from the issue. You
              can refuse and still finish.
            </p>
          </div>
        ) : (
          <p className="mt-1 text-muted">Press this when you begin, so that the reporters see it is in progress.</p>
        )}
        {failure && <p role="alert" className="mt-3 font-semibold text-danger">{failure}</p>}
        <Button type="submit" className="mt-4 w-full sm:w-auto" disabled={busy}>
          {busy ? 'Sending…' : started ? 'Mark as repaired' : 'Start work'}
        </Button>
      </form>
    </Card>
  )
}
