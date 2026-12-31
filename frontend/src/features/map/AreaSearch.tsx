import { Search } from 'lucide-react'
import { useId, useState, type FormEvent } from 'react'
import { searchArea, type Area } from './searchArea'

export function AreaSearch({ onChoose }: { onChoose: (area: Area) => void }) {
  const id = useId()
  const [text, setText] = useState('')
  const [found, setFound] = useState<Area[] | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function search(event: FormEvent) {
    event.preventDefault()
    if (!text.trim()) return
    setBusy(true)
    setFound(null)
    setMessage(null)
    try {
      const areas = await searchArea(text.trim())
      if (areas.length === 1) onChoose(areas[0])
      else if (areas.length > 1) setFound(areas)
      setMessage(areas.length === 0 ? `Nothing found for “${text.trim()}”. Try a neighbourhood or a street.` : null)
    } catch {
      setMessage('The place search did not answer. You can still move the map.')
    }
    setBusy(false)
  }

  return (
    <div>
      <form role="search" onSubmit={search}>
        <label htmlFor={id} className="block font-semibold">Search an area</label>
        <div className="mt-1.5 flex">
          <input id={id} type="search" value={text} placeholder="Banjara Hills" onChange={(event) => setText(event.target.value)}
            className="min-h-12 w-full min-w-0 rounded-l-lg border border-r-0 border-control bg-surface px-3 placeholder:text-muted" />
          <button type="submit" disabled={busy} aria-label="Search"
            className="grid w-12 shrink-0 place-items-center rounded-r-lg bg-primary text-on-primary hover:bg-primary-strong disabled:opacity-60">
            <Search className="size-5" aria-hidden="true" />
          </button>
        </div>
      </form>
      <div role="status">
        {busy && <p className="mt-2 text-caption text-muted">Searching…</p>}
        {message && <p className="mt-2 text-caption">{message}</p>}
      </div>
      {found && (
        <ul className="mt-2 divide-y divide-line overflow-hidden rounded-lg border border-line bg-surface">
          {found.map((area) => (
            <li key={area.name}>
              <button type="button" className="min-h-11 w-full px-3 py-2 text-left text-caption -outline-offset-3 hover:bg-primary-tint"
                onClick={() => { onChoose(area); setFound(null) }}>
                {area.name}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
