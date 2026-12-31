import { useCallback, useState, type FormEvent } from 'react'
import { toProblem } from '../../api/problem'
import { useLoaded } from '../../api/useLoaded'
import { confirmFix, disputeFix, getFix, type FixToJudge } from '../../api/verification'
import { Button } from '../../components/Button'
import { formatDate } from '../../components/formatDate'
import { TextArea } from '../../components/Input'
import { useToast } from '../../components/toast'
import { PhotoPicker } from './PhotoPicker'
import type { PickedPhoto } from './photos'
import { ReportPhoto } from './ReportPhoto'

/** Asks a reporter whether the repair worked. Only their answers can close an issue as verified. */
export function FixQuestion({ issueId, onAnswered }: { issueId: number; onAnswered: () => void }) {
  const load = useCallback((signal: AbortSignal) => getFix(issueId, signal), [issueId])
  const { data: fix, failure, reload } = useLoaded(load)

  return (
    <section aria-label="Is it fixed?" className="mt-4 rounded-lg border border-line bg-canvas p-4">
      <h4 className="font-semibold">Is it fixed?</h4>
      {failure ? (
        <>
          <p role="alert" className="mt-1 text-danger">{failure}</p>
          <Button variant="secondary" className="mt-3" onClick={reload}>Try again</Button>
        </>
      ) : fix ? (
        <Fix issueId={issueId} fix={fix} onAnswered={onAnswered} />
      ) : (
        <p role="status" className="mt-1 text-muted">Loading the photos of the repair…</p>
      )}
    </section>
  )
}

function Fix({ issueId, fix, onAnswered }: { issueId: number; fix: FixToJudge; onAnswered: () => void }) {
  const { round, afterPhotoIds, myAnswer, mayAnswer, votes } = fix
  const showToast = useToast()
  const [disputing, setDisputing] = useState(false)
  const [photos, setPhotos] = useState<PickedPhoto[]>([])
  const [comment, setComment] = useState('')
  const [busy, setBusy] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [failure, setFailure] = useState<string | null>(null)

  async function send(answer: () => Promise<void>, thanks: string) {
    setBusy(true)
    setErrors({})
    setFailure(null)
    try {
      await answer()
      showToast(thanks)
      onAnswered()
    } catch (error) {
      const { status, message, fields } = toProblem(error)
      if (status === 409) {
        // Someone else's answer came first, or the time ended. The list shows what is true now.
        showToast(message, 'error')
        onAnswered()
        return
      }
      setErrors(fields)
      if (Object.keys(fields).length === 0) setFailure(message)
      setBusy(false)
    }
  }

  function dispute(event: FormEvent) {
    event.preventDefault()
    if (photos.length === 0) {
      setErrors({ photos: 'Add at least one photo of the problem as it is now.' })
      return
    }
    void send(() => disputeFix(issueId, round, comment, photos.map((p) => p.file)), 'Thank you. The issue is open again.')
  }

  return (
    <>
      <p className="mt-1 text-muted">The team says the work is done. This is what it looks like now:</p>
      <div className="mt-2 flex flex-wrap gap-2">
        {afterPhotoIds.map((id, index) => <ReportPhoto key={id} id={id} label={`photo ${index + 1} of the repair`} />)}
      </div>
      <p className="mt-3 text-caption text-muted">
        {votes.confirmed} of {votes.voters} {votes.voters === 1 ? 'person has' : 'people have'} confirmed. More than half
        are needed by {formatDate(votes.closesAt)}. After that it closes as not verified.
      </p>
      {myAnswer !== null ? (
        <p className="mt-3 font-semibold">You confirmed this repair. Thank you.</p>
      ) : !mayAnswer ? (
        <p className="mt-3 font-semibold">Staff cannot judge a repair, so the citizens who reported it decide.</p>
      ) : disputing ? (
        <form noValidate onSubmit={dispute} className="mt-4 space-y-5">
          <PhotoPicker photos={photos} label="Photos of the problem now" hint="Add 1 to 3 photos. Avoid faces and number plates."
            onChange={(update) => { setPhotos(update); setErrors({}) }} error={errors.photos} />
          <TextArea label="What is still wrong? (optional)" rows={3} maxLength={500} value={comment} error={errors.comment}
            hint="Only the team reads this." onChange={(event) => setComment(event.target.value)} />
          {failure && <p role="alert" className="font-semibold text-danger">{failure}</p>}
          <div className="flex flex-col gap-3 sm:flex-row">
            <Button type="submit" disabled={busy}>{busy ? 'Sending…' : 'Send and reopen'}</Button>
            <Button variant="secondary" disabled={busy} onClick={() => setDisputing(false)}>Back</Button>
          </div>
        </form>
      ) : (
        <>
          {failure && <p role="alert" className="mt-3 font-semibold text-danger">{failure}</p>}
          <div className="mt-4 flex flex-col gap-3 sm:flex-row">
            <Button disabled={busy} onClick={() => void send(() => confirmFix(issueId, round), 'Thank you for checking.')}>
              Yes, it is fixed
            </Button>
            <Button variant="secondary" disabled={busy} onClick={() => setDisputing(true)}>No, it is not</Button>
          </div>
        </>
      )}
    </>
  )
}
