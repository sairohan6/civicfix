import { Check, Pencil } from 'lucide-react'
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { toProblem } from '../../api/problem'
import { getCategories, submitReport, type Category } from '../../api/reports'
import { useLoaded } from '../../api/useLoaded'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { LoadFailure } from '../../components/EmptyState'
import { TextArea } from '../../components/Input'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'
import { useToast } from '../../components/toast'
import { PlaceMap } from '../map/PlaceMap'
import { CategoryChoice } from './CategoryChoice'
import { clearDraft, loadDraft, loadDraftPhotos, newDraft, saveDraft, saveDraftPhotos, type Draft } from './draft'
import { LocationPicker } from './LocationPicker'
import { NearbyChoice, OtherCategories } from './NearbyChoice'
import { PhotoPicker } from './PhotoPicker'
import type { PickedPhoto } from './photos'
import { useNearby } from './useNearby'
import { usePhotos } from './usePhotos'

interface Start {
  draft: Draft
  photos: File[]
  restored: boolean
}

export function ReportPage() {
  const { user } = useSession()
  const userId = user?.id ?? 0
  const { data: categories, failure, reload } = useLoaded(getCategories)
  const [start, setStart] = useState<Start | null>(null)

  useEffect(() => {
    let active = true
    void loadDraftPhotos(userId).then((photos) => {
      const draft = loadDraft(userId)
      if (active) setStart({ draft: draft ?? newDraft(), photos: draft ? photos : [], restored: draft !== null })
    })
    return () => {
      active = false
    }
  }, [userId])

  return (
    <Page>
      <PageHeader title="Report a problem" />
      <div className="mt-5">
        {failure ? <LoadFailure title="The form did not load" message={failure} onRetry={reload} />
          : categories && start ? (
            <ReportForm key={start.draft.idempotencyKey} userId={userId} categories={categories} start={start}
              onStartAgain={() => void clearDraft(userId).then(() => setStart({ draft: newDraft(), photos: [], restored: false }))} />
          )
          : <CardListSkeleton label="Loading the form" cards={2} />}
      </div>
    </Page>
  )
}

const steps = ['Problem', 'Photos', 'Place', 'Check'] as const

type Field = 'categoryId' | 'description' | 'photos' | 'location' | 'nearby'
type Errors = Partial<Record<Field, string>>
const stepOf: Record<Field, number> = { categoryId: 0, description: 0, photos: 1, location: 2, nearby: 2 }

interface FormProps {
  userId: number
  categories: Category[]
  start: Start
  onStartAgain: () => void
}

function ReportForm({ userId, categories, start, onStartAgain }: FormProps) {
  const navigate = useNavigate()
  const showToast = useToast()
  const [params, setParams] = useSearchParams()
  const [draft, setDraft] = useState(start.draft)
  const { categoryId, description, place, idempotencyKey } = draft
  const [photos, setPhotos] = usePhotos()
  const nearby = useNearby(categoryId, place)
  const [errors, setErrors] = useState<Errors>({})
  const [failure, setFailure] = useState<string | null>(null)
  const [sending, setSending] = useState(false)

  useEffect(() => {
    setPhotos(start.photos.map((file) => ({ id: crypto.randomUUID(), file, previewUrl: URL.createObjectURL(file) })))
  }, [start, setPhotos])

  const missing = check()
  // The step is in the address, so the phone's back button goes one step back and not out of the form.
  const firstOpen = Math.min(3, ...Object.keys(missing).map((field) => stepOf[field as Field]))
  const [begun, setBegun] = useState(start.restored)
  const asked = Math.max(0, Math.min(3, (Number(params.get('step')) || 1) - 1))
  // An old address with a later step means nothing without its draft.
  const step = begun ? asked : 0

  // Counts refused attempts and step changes, so that focus moves then, and not while someone is typing.
  const form = useRef<HTMLFormElement>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const [refused, setRefused] = useState(0)
  useEffect(() => {
    if (refused > 0) form.current?.querySelector<HTMLElement>('[aria-invalid="true"], [data-invalid="true"]')?.focus()
  }, [refused])
  const shownStep = useRef(step)
  useEffect(() => {
    if (shownStep.current === step) return
    shownStep.current = step
    heading.current?.focus()
    scrollTo({ top: 0 })
  }, [step])

  function change(update: Partial<Draft>, field: Field) {
    const next = { ...draft, ...update }
    setDraft(next)
    saveDraft(userId, next)
    clear(field)
  }

  function changePhotos(update: (before: PickedPhoto[]) => PickedPhoto[]) {
    setPhotos((before) => {
      const next = update(before)
      void saveDraftPhotos(userId, next.map((photo) => photo.file))
      return next
    })
    saveDraft(userId, draft)
    clear('photos')
  }

  const clear = (...fields: Field[]) =>
    setErrors((before) => Object.fromEntries(Object.entries(before).filter(([name]) => !fields.includes(name as Field))))

  function check(): Errors {
    const length = [...description.trim()].length
    return {
      ...(!categoryId && { categoryId: 'Choose a category.' }),
      ...((length < 10 || length > 2000) && { description: 'Use 10 to 2000 characters.' }),
      ...(photos.length === 0 && { photos: 'Add at least one photo.' }),
      ...(!place && { location: 'Set the location.' }),
      ...(nearby.needsChoice && { nearby: 'Choose one, so the same problem is not reported twice.' }),
    }
  }

  function goTo(index: number) {
    setBegun(true)
    setFailure(null)
    setParams({ step: String(index + 1) })
  }

  function refuse(found: Errors) {
    setErrors(found)
    const first = Math.min(...Object.keys(found).map((field) => stepOf[field as Field] ?? step))
    if (first !== step) goTo(first)
    // After the other step has been drawn.
    setTimeout(() => setRefused((n) => n + 1))
  }

  async function next(event: FormEvent) {
    event.preventDefault()
    if (step < 3) {
      const here = Object.fromEntries(Object.entries(missing).filter(([field]) => stepOf[field as Field] === step)) as Errors
      if (Object.keys(here).length > 0) refuse(here)
      else goTo(step + 1)
      return
    }
    if (Object.keys(missing).length > 0 || !place) {
      refuse(missing)
      return
    }
    setFailure(null)
    setSending(true)
    try {
      await submitReport({ categoryId, description, place, photos: photos.map((p) => p.file), ...nearby.answer }, idempotencyKey)
      await clearDraft(userId)
      showToast('Your report was sent.')
      navigate('/')
    } catch (error) {
      const { status, message, fields, candidates } = toProblem(error)
      setSending(false)
      if (candidates?.length) {
        nearby.replace(candidates)
        refuse({ nearby: message })
        return
      }
      const { latitude, longitude, gpsAccuracyM, ...rest } = fields
      const location = latitude ?? longitude ?? gpsAccuracyM
      const found: Errors = { ...rest, ...(location && { location }) }
      if (Object.keys(found).length > 0) refuse(found)
      setFailure(status && status < 500 ? message : `${message} Your report is saved on this device, so nothing is lost.`)
    }
  }

  return (
    <>
      {start.restored && step === 0 && (
        <div className="mb-4 flex flex-wrap items-center justify-between gap-x-4 gap-y-2 rounded-lg bg-primary-tint px-4 py-2">
          <p>We kept what you had already filled in.</p>
          <Button variant="quiet" className="px-3" onClick={onStartAgain}>Start again</Button>
        </div>
      )}
      <Progress step={step} reachable={firstOpen} onStep={goTo} />
      <Card className="mt-4">
        <form ref={form} noValidate onSubmit={next} aria-label="Report a problem">
          <h2 ref={heading} tabIndex={-1} className="text-heading outline-none">
            <span className="sr-only">Step {step + 1} of 4: </span>
            {['Tell us what is wrong', 'Show it', 'Mark the place', 'Check and send'][step]}
          </h2>
          <div className="mt-5 space-y-7">
            {step === 0 && (
              <>
                <CategoryChoice categories={categories} value={categoryId} error={errors.categoryId}
                  onChange={(value) => change({ categoryId: value }, 'categoryId')} />
                <TextArea label="Describe it" required maxLength={2000} rows={4} value={description} error={errors.description}
                  hint="What is wrong, and anything that helps the team find it. At least 10 characters."
                  onChange={(event) => change({ description: event.target.value }, 'description')} />
              </>
            )}
            {step === 1 && <PhotoPicker photos={photos} onChange={changePhotos} error={errors.photos} />}
            {step === 2 && (
              <>
                <LocationPicker place={place} onChange={(value) => change({ place: value }, 'location')} error={errors.location} />
                <NearbyChoice nearby={nearby} error={errors.nearby} onChoose={() => clear('nearby')} />
                <OtherCategories issues={nearby.others} onSwitch={(id) => {
                  change({ categoryId: String(id) }, 'categoryId')
                  clear('nearby')
                  showToast('The category was changed.')
                  // The button that was pressed is about to disappear.
                  heading.current?.focus()
                }} />
              </>
            )}
            {step === 3 && (
              <Review category={categories.find((c) => String(c.id) === categoryId)?.name} draft={draft} photos={photos}
                joining={nearby.answer.joinIssueId} onEdit={goTo} />
            )}
          </div>
          {failure && <p role="alert" className="mt-5 rounded-lg bg-danger-tint px-4 py-3 font-semibold text-danger">{failure}</p>}
          <div className="mt-7 flex flex-col-reverse gap-3 sm:flex-row sm:justify-between">
            {step > 0 ? <Button variant="secondary" disabled={sending} onClick={() => goTo(step - 1)}>Back</Button> : <span />}
            <Button type="submit" disabled={sending} className="sm:min-w-40">
              {step < 3 ? 'Continue' : sending ? 'Sending…' : failure ? 'Try again' : 'Send report'}
            </Button>
          </div>
        </form>
      </Card>
    </>
  )
}

/** Where you are. Finished steps are buttons, so a mistake is one tap away. */
function Progress({ step, reachable, onStep }: { step: number; reachable: number; onStep: (step: number) => void }) {
  return (
    <nav aria-label="Steps">
      <ol className="grid grid-cols-4 gap-2">
        {steps.map((name, index) => {
          const done = index < step
          return (
            <li key={name}>
              <button type="button" disabled={index > reachable && index > step} aria-current={index === step ? 'step' : undefined} onClick={() => onStep(index)}
                className="w-full rounded-md pb-1 text-left text-caption font-semibold text-muted aria-[current=step]:text-primary">
                <span aria-hidden="true" className="mb-2 block h-1.5 overflow-hidden rounded-full bg-line">
                  <span className={`block h-full rounded-full bg-primary motion-safe:transition-[width] motion-safe:duration-200 ${index <= step ? 'w-full' : 'w-0'}`} />
                </span>
                <span className="flex min-h-8 items-center gap-1">
                  {done && <Check className="size-4 shrink-0 text-primary" aria-hidden="true" />}
                  {name}{done && <span className="sr-only">, done</span>}
                </span>
              </button>
            </li>
          )
        })}
      </ol>
    </nav>
  )
}

function Review({ category, draft: { description, place }, photos, joining, onEdit }: {
  category?: string
  draft: Draft
  photos: PickedPhoto[]
  joining: number | null
  onEdit: (step: number) => void
}) {
  return (
    <>
      <dl className="divide-y divide-line border-y border-line">
        <Answer label="Problem" onEdit={() => onEdit(0)}>
          <p className="font-semibold">{category}</p>
          <p className="mt-1 break-words whitespace-pre-line">{description}</p>
        </Answer>
        <Answer label="Photos" onEdit={() => onEdit(1)}>
          <ul className="flex flex-wrap gap-2">
            {photos.map((photo, index) => (
              <li key={photo.id}><img src={photo.previewUrl} alt={`Photo ${index + 1}`} className="size-20 rounded-lg border border-line object-cover" /></li>
            ))}
          </ul>
        </Answer>
        <Answer label="Place" onEdit={() => onEdit(2)}>
          {place && <PlaceMap latitude={place.latitude} longitude={place.longitude} label="Location of the problem" small />}
          {joining && <p className="mt-2 font-semibold">You join issue #{joining}, which others have reported.</p>}
        </Answer>
      </dl>
      <p className="text-caption text-muted">
        Your name is never shown publicly. Photos stay private until an admin approves them.
      </p>
    </>
  )
}

function Answer({ label, onEdit, children }: { label: string; onEdit: () => void; children: ReactNode }) {
  return (
    <div className="py-4">
      <dt className="flex items-center justify-between gap-3 text-caption font-semibold text-muted">
        {label}
        <Button variant="quiet" className="-my-2 -mr-3 px-3" aria-label={`Change ${label.toLowerCase()}`} onClick={onEdit}>
          <Pencil className="size-4" aria-hidden="true" />Change
        </Button>
      </dt>
      <dd className="mt-2">{children}</dd>
    </div>
  )
}
