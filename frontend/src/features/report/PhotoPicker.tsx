import { Camera, ImagePlus, X } from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
import { Button } from '../../components/Button'
import { FieldGroup } from '../../components/FieldShell'
import { maxPhotos, preparePhoto, type PickedPhoto } from './photos'

interface Props {
  photos: PickedPhoto[]
  onChange: (update: (photos: PickedPhoto[]) => PickedPhoto[]) => void
  error?: string
  label?: string
  hint?: string
}

const problemHint = `Add 1 to ${maxPhotos} photos of the problem. Avoid faces and number plates.`

export function PhotoPicker({ photos, onChange, error, label = 'Photos', hint = problemHint }: Props) {
  const id = useId()
  const camera = useRef<HTMLInputElement>(null)
  const gallery = useRef<HTMLInputElement>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  // Previews hold the photo in memory until they are released.
  const current = useRef(photos)
  useEffect(() => {
    current.current = photos
  }, [photos])
  useEffect(() => () => current.current.forEach((photo) => URL.revokeObjectURL(photo.previewUrl)), [])

  async function add(input: HTMLInputElement) {
    const files = [...(input.files ?? [])]
    input.value = '' // so that choosing the same file again still counts as a change
    if (files.length === 0) return
    const room = maxPhotos - photos.length
    let message = files.length > room ? `Only ${maxPhotos} photos can be added. The rest were left out.` : null
    setBusy(true)
    const added: PickedPhoto[] = []
    for (const file of files.slice(0, room)) {
      try {
        added.push(await preparePhoto(file))
      } catch (reason) {
        message = (reason as Error).message
      }
    }
    onChange((before) => [...before, ...added])
    setProblem(message)
    setBusy(false)
  }

  function remove(photo: PickedPhoto) {
    URL.revokeObjectURL(photo.previewUrl)
    setProblem(null)
    onChange((before) => before.filter((p) => p.id !== photo.id))
  }

  const full = photos.length >= maxPhotos
  return (
    <FieldGroup id={id} label={label} hint={hint} error={problem ?? error}>
      {photos.length > 0 && (
        <ul className="mt-2 grid grid-cols-3 gap-3 sm:max-w-md">
          {photos.map((photo, index) => (
            <li key={photo.id} className="relative">
              <img src={photo.previewUrl} alt={`Photo ${index + 1}`} className="aspect-square w-full rounded-lg border border-line object-cover" />
              <button type="button" aria-label={`Remove photo ${index + 1}`} onClick={() => remove(photo)}
                className="absolute top-0 right-0 grid size-11 place-items-center rounded-tr-lg rounded-bl-lg bg-surface text-ink hover:bg-canvas">
                <X className="size-5" aria-hidden="true" />
              </button>
            </li>
          ))}
        </ul>
      )}
      {!full && (
        <div className="mt-3 flex flex-col gap-3 sm:flex-row">
          {/* Only touch devices have a camera to open; elsewhere both buttons would do the same. */}
          <div className="hidden pointer-coarse:grid">
            <Button variant="secondary" disabled={busy} onClick={() => camera.current?.click()}>
              <Camera className="size-5" aria-hidden="true" />Take a photo
            </Button>
          </div>
          <Button variant="secondary" disabled={busy} onClick={() => gallery.current?.click()}>
            <ImagePlus className="size-5" aria-hidden="true" />{busy ? 'Preparing…' : 'Choose photos'}
          </Button>
        </div>
      )}
      <input ref={camera} type="file" accept="image/jpeg,image/png" capture="environment" hidden
        onChange={(event) => void add(event.currentTarget)} />
      <input ref={gallery} type="file" accept="image/jpeg,image/png" multiple hidden data-testid="photo-input"
        onChange={(event) => void add(event.currentTarget)} />
    </FieldGroup>
  )
}
