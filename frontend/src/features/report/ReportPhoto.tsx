import { X } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { getPhoto } from '../../api/reports'

/** A thumbnail that opens the whole photo. Fetched only when it is about to scroll into view. */
export function ReportPhoto({ id, label }: { id: number; label: string }) {
  const button = useRef<HTMLButtonElement>(null)
  const dialog = useRef<HTMLDialogElement>(null)
  const [url, setUrl] = useState<string | null>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    const abort = new AbortController()
    let objectUrl: string | null = null
    const load = () =>
      getPhoto(id, abort.signal)
        .then((blob) => {
          if (abort.signal.aborted) return
          objectUrl = URL.createObjectURL(blob)
          setUrl(objectUrl)
        })
        .catch(() => {
          if (!abort.signal.aborted) setFailed(true)
        })
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        observer.disconnect()
        void load()
      }
    }, { rootMargin: '200px' })
    if (button.current) observer.observe(button.current)
    return () => {
      observer.disconnect()
      abort.abort()
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [id])

  return (
    <>
      <button ref={button} type="button" disabled={!url} aria-label={url ? `Open ${label}` : failed ? `${label} did not load` : `Loading ${label}`}
        onClick={() => dialog.current?.showModal()}
        className="grid size-20 place-items-center overflow-hidden rounded-lg border border-line bg-canvas text-caption text-muted">
        {url ? <img src={url} alt="" className="size-full object-cover" /> : failed ? 'Not loaded' : null}
      </button>
      <dialog ref={dialog} aria-label={label} className="m-auto max-w-[min(64rem,calc(100vw-2rem))] rounded-xl bg-surface p-3 backdrop:bg-ink/70">
        <form method="dialog" className="flex justify-end">
          <button aria-label="Close photo" className="grid size-12 place-items-center rounded-lg text-ink hover:bg-canvas">
            <X className="size-6" aria-hidden="true" />
          </button>
        </form>
        {url && <img src={url} alt={label} className="max-h-[calc(100dvh-8rem)] max-w-full rounded-lg object-contain" />}
      </dialog>
    </>
  )
}
