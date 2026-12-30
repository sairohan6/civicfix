import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { toProblem } from '../../api/problem'
import { getCategories, submitReport, type Category, type Place } from '../../api/reports'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { EmptyState } from '../../components/EmptyState'
import { Select, TextArea } from '../../components/Input'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'
import { useToast } from '../../components/toast'
import { LocationPicker } from './LocationPicker'
import { NearbyChoice, OtherCategories } from './NearbyChoice'
import { PhotoPicker } from './PhotoPicker'
import type { PickedPhoto } from './photos'
import { useNearby } from './useNearby'

export function ReportPage() {
  const [categories, setCategories] = useState<Category[] | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const abort = new AbortController()
    getCategories(abort.signal)
      .then(setCategories)
      .catch((error: unknown) => {
        if (!abort.signal.aborted) setFailure(toProblem(error).message)
      })
    return () => abort.abort()
  }, [attempt])

  return (
    <div className="mx-auto max-w-3xl px-5 py-6 lg:px-10 lg:py-10">
      <PageHeader title="Report a problem" />
      <div className="mt-5">
        {failure ? (
          <EmptyState title="The form did not load" action={
            <Button variant="secondary" onClick={() => { setFailure(null); setAttempt((n) => n + 1) }}>Try again</Button>
          }>
            <p role="alert">{failure}</p>
          </EmptyState>
        ) : categories ? (
          <ReportForm categories={categories} />
        ) : (
          <CardListSkeleton label="Loading the form" cards={2} />
        )}
      </div>
    </div>
  )
}

type Errors = Partial<Record<'categoryId' | 'photos' | 'location' | 'nearby' | 'description', string>>

function ReportForm({ categories }: { categories: Category[] }) {
  const navigate = useNavigate()
  const showToast = useToast()
  const form = useRef<HTMLFormElement>(null)
  // One key for the life of this form: sending again after a lost connection cannot make a duplicate.
  const [idempotencyKey] = useState(() => crypto.randomUUID())
  const [categoryId, setCategoryId] = useState('')
  const [photos, setPhotos] = useState<PickedPhoto[]>([])
  const [place, setPlace] = useState<Place | null>(null)
  const nearby = useNearby(categoryId, place)
  const [description, setDescription] = useState('')
  const [errors, setErrors] = useState<Errors>({})
  const [failure, setFailure] = useState<string | null>(null)
  const [sending, setSending] = useState(false)

  // Counts refused attempts, so focus moves to the first problem then, and not while someone is typing.
  const [refused, setRefused] = useState(0)
  useEffect(() => {
    form.current?.querySelector<HTMLElement>('[aria-invalid="true"], [data-invalid="true"]')?.focus()
  }, [refused])

  const clear = (field: keyof Errors) => setErrors((before) => ({ ...before, [field]: undefined }))

  function switchCategory(id: number) {
    setCategoryId(String(id))
    setErrors((before) => ({ ...before, categoryId: undefined, nearby: undefined }))
    // The button that was pressed is about to disappear, so move to the field it changed.
    form.current?.querySelector('select')?.focus()
  }

  function check(): Errors {
    const length = [...description.trim()].length
    return {
      ...(!categoryId && { categoryId: 'Choose a category.' }),
      ...(photos.length === 0 && { photos: 'Add at least one photo.' }),
      ...(!place && { location: 'Set the location.' }),
      ...(nearby.needsChoice && { nearby: 'Choose one, so the same problem is not reported twice.' }),
      ...((length < 10 || length > 2000) && { description: 'Use 10 to 2000 characters.' }),
    }
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    const found = check()
    setErrors(found)
    setFailure(null)
    if (Object.keys(found).length > 0 || !place) {
      setRefused((n) => n + 1)
      return
    }
    setSending(true)
    try {
      await submitReport({ categoryId, description, place, photos: photos.map((p) => p.file), ...nearby.answer }, idempotencyKey)
      showToast('Your report was sent.')
      navigate('/')
    } catch (error) {
      const { message, fields, candidates } = toProblem(error)
      const { latitude, longitude, gpsAccuracyM, ...rest } = fields
      const location = latitude ?? longitude ?? gpsAccuracyM
      if (candidates) nearby.replace(candidates)
      setErrors({ ...rest, ...(location && { location }), ...(candidates?.length && { nearby: message }) })
      setRefused((n) => n + 1)
      setFailure(candidates?.length ? null : message)
      setSending(false)
    }
  }

  return (
    <Card>
      <form ref={form} noValidate onSubmit={submit} className="space-y-7">
        <Select label="What is the problem?" required value={categoryId} error={errors.categoryId}
          onChange={(event) => { setCategoryId(event.target.value); clear('categoryId') }}>
          <option value="" disabled>Choose a category</option>
          {categories.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
        </Select>
        <PhotoPicker photos={photos} onChange={(update) => { setPhotos(update); clear('photos') }} error={errors.photos} />
        <LocationPicker place={place} onChange={(next) => { setPlace(next); clear('location') }} error={errors.location} />
        <NearbyChoice nearby={nearby} error={errors.nearby} onChoose={() => clear('nearby')} />
        <OtherCategories issues={nearby.others} onSwitch={switchCategory} />
        <TextArea label="Describe it" required maxLength={2000} value={description} error={errors.description}
          hint="What is wrong, and anything that helps the team find it. At least 10 characters."
          onChange={(event) => { setDescription(event.target.value); clear('description') }} />
        <div>
          {failure && <p role="alert" className="mb-3 rounded-lg bg-danger-tint px-4 py-3 font-semibold text-danger">{failure}</p>}
          <Button type="submit" className="w-full" disabled={sending}>{sending ? 'Sending…' : 'Send report'}</Button>
          <p className="mt-3 text-caption text-muted">
            Your name is never shown publicly. Photos stay private until an admin approves them.
          </p>
        </div>
      </form>
    </Card>
  )
}
