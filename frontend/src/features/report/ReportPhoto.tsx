import { X } from 'lucide-react'
import { useRef } from 'react'
import { usePhoto, type PhotoSource } from '../../api/usePhoto'

interface Props extends PhotoSource {
  label: string
  /** A small square, or as wide as the space it is in. */
  size?: 'small' | 'wide'
}

const sizes = { small: 'size-20', wide: 'aspect-4/3 w-full' }

/** A photo that opens in full. */
export function ReportPhoto({ id, isPublic, label, size = 'small' }: Props) {
  const button = useRef<HTMLButtonElement>(null)
  const dialog = useRef<HTMLDialogElement>(null)
  const { url, failed } = usePhoto({ id, isPublic }, button)

  return (
    <>
      <button ref={button} type="button" disabled={!url} aria-label={url ? `Open ${label}` : failed ? `${label} did not load` : `Loading ${label}`}
        onClick={() => dialog.current?.showModal()}
        className={`grid place-items-center overflow-hidden rounded-lg border border-line bg-canvas text-caption text-muted ${sizes[size]}`}>
        {url ? <img src={url} alt="" loading="lazy" className="size-full object-cover" /> : failed ? 'Not loaded' : null}
      </button>
      <dialog ref={dialog} aria-label={label} onClick={(event) => event.target === dialog.current && dialog.current.close()}
        className="m-auto max-w-[min(64rem,calc(100vw-2rem))] rounded-xl bg-surface p-3 text-ink backdrop:bg-black/70">
        <form method="dialog" className="flex items-center justify-between gap-3 pl-1">
          <span className="text-caption text-muted first-letter:uppercase">{label}</span>
          <button aria-label="Close photo" className="grid size-12 place-items-center rounded-lg text-ink hover:bg-canvas">
            <X className="size-6" aria-hidden="true" />
          </button>
        </form>
        {url && <img src={url} alt={label} loading="lazy" className="max-h-[calc(100dvh-8rem)] max-w-full rounded-lg object-contain" />}
      </dialog>
    </>
  )
}
