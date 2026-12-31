import type { Map as LeafletMap } from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useCallback, useEffect, useState } from 'react'
import { MapContainer, Marker, Popup, TileLayer, useMapEvents, ZoomControl } from 'react-leaflet'
import { getPublicIssues, publicPhotoUrl, type PublicIssue, type PublicIssues } from '../../api/issues'
import { toProblem } from '../../api/problem'
import { getCategories, type Category } from '../../api/reports'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { EmptyState } from '../../components/EmptyState'
import { formatDate } from '../../components/formatDate'
import { Select } from '../../components/Input'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'
import { placeZoom, startView, tiles } from './mapConfig'
import { statusPin } from './statusPin'

const statusFilters = {
  open: { label: 'Not finished', statuses: 'REPORTED,UNDER_REVIEW,ASSIGNED,IN_PROGRESS,RESOLVED' },
  closed: { label: 'Closed', statuses: 'CLOSED' },
  all: { label: 'All', statuses: undefined },
}
type StatusFilter = keyof typeof statusFilters

const listLimit = 20

export function MapPage() {
  const [map, setMap] = useState<LeafletMap | null>(null)
  const [bbox, setBbox] = useState<string | null>(null)
  const [categories, setCategories] = useState<Category[]>([])
  const [category, setCategory] = useState('')
  const [status, setStatus] = useState<StatusFilter>('open')
  const [found, setFound] = useState<PublicIssues | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const abort = new AbortController()
    getCategories(abort.signal).then(setCategories).catch(() => {}) // The map works without the filter.
    return () => abort.abort()
  }, [])

  useEffect(() => {
    if (!bbox) return
    const abort = new AbortController()
    // Dragging and zooming fire many moves; wait until the map rests.
    const timer = setTimeout(() => {
      getPublicIssues({ bbox, category: category || undefined, status: statusFilters[status].statuses }, abort.signal)
        .then((result) => {
          setFound(result)
          setFailure(null)
        })
        .catch((error: unknown) => {
          if (!abort.signal.aborted) setFailure(toProblem(error).message)
        })
    }, 250)
    return () => {
      clearTimeout(timer)
      abort.abort()
    }
  }, [bbox, category, status, attempt])

  const onMove = useCallback((moved: LeafletMap) => setBbox(boxOf(moved)), [])

  function show(issue: PublicIssue) {
    map?.setView([issue.latitude, issue.longitude], placeZoom, { animate: false })
    map?.getContainer().scrollIntoView({ block: 'center' })
  }

  return (
    <div className="mx-auto max-w-5xl px-5 py-6 lg:px-10 lg:py-10">
      <PageHeader title="Problem map">
        <p>Places are approximate. Names and descriptions are never shown, and photos only after an admin has checked them.</p>
      </PageHeader>
      <div className="mt-5 grid gap-4 sm:grid-cols-2">
        <Select label="Category" value={category} onChange={(event) => setCategory(event.target.value)}>
          <option value="">All categories</option>
          {categories.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
        </Select>
        <Select label="Status" value={status} onChange={(event) => setStatus(event.target.value as StatusFilter)}>
          {Object.entries(statusFilters).map(([key, { label }]) => <option key={key} value={key}>{label}</option>)}
        </Select>
      </div>
      <div className="isolate mt-4 h-[55dvh] min-h-80 overflow-hidden rounded-xl border border-control">
        <MapContainer ref={setMap} center={startView.center} zoom={startView.zoom} scrollWheelZoom={false}
          fadeAnimation={false} zoomAnimation={false} zoomControl={false} className="size-full">
          <TileLayer {...tiles} />
          {/* The default corner, top left, would cover popups on a phone. */}
          <ZoomControl position="bottomright" />
          <Moves onMove={onMove} />
          {found?.items.map((issue) => (
            <Marker key={issue.id} position={[issue.latitude, issue.longitude]} icon={statusPin(issue)} alt={issue.category}>
              <Popup autoPan={false}><Summary issue={issue} /></Popup>
            </Marker>
          ))}
        </MapContainer>
      </div>
      <section className="mt-6" aria-labelledby="in-view">
        <h2 id="in-view" className="text-heading">In this area</h2>
        <div className="mt-3">
          {failure ? (
            <EmptyState title="The problems did not load"
              action={<Button variant="secondary" onClick={() => setAttempt((n) => n + 1)}>Try again</Button>}>
              <p role="alert">{failure}</p>
            </EmptyState>
          ) : found ? (
            <Results found={found} onShow={show} />
          ) : (
            <CardListSkeleton label="Loading problems" />
          )}
        </div>
      </section>
    </div>
  )
}

function Results({ found: { items, truncated }, onShow }: { found: PublicIssues; onShow: (issue: PublicIssue) => void }) {
  if (items.length === 0) {
    return (
      <EmptyState title="Nothing to show here">
        <p>No problem in this part of the map matches the filters. Move the map, zoom out or change the filters.</p>
      </EmptyState>
    )
  }
  return (
    <>
      <p role="status" className="mb-3 text-muted">
        {truncated
          ? `Showing the newest ${items.length} problems on the map. Zoom in to see the rest.`
          : `${items.length} ${items.length === 1 ? 'problem' : 'problems'}`}
        {items.length > listLimit && ` The newest ${listLimit} are listed.`}
      </p>
      <ul className="grid gap-3 sm:grid-cols-2">
        {items.slice(0, listLimit).map((issue) => (
          <li key={issue.id}>
            <Card className="flex h-full flex-col">
              <Summary issue={issue} />
              <Button variant="secondary" className="mt-4 self-start" onClick={() => onShow(issue)}>
                Show on map<span className="sr-only">: {issue.category}, {formatDate(issue.reportedAt)}</span>
              </Button>
            </Card>
          </li>
        ))}
      </ul>
    </>
  )
}

/** Used in both places, so that a pin's colour always comes with its label. */
function Summary({ issue }: { issue: PublicIssue }) {
  return (
    <div className="font-sans text-body text-ink">
      <h3 className="font-semibold">{issue.category}</h3>
      <div className="mt-1.5"><StatusBadge status={issue.status} closureReason={issue.closureReason} /></div>
      <div className="mt-1.5 text-caption text-muted">Reported on {formatDate(issue.reportedAt)}</div>
      {issue.photos.length > 0 && (
        <ul className="mt-2 flex flex-wrap gap-2">
          {issue.photos.map(({ id, afterRepair }) => {
            const when = afterRepair ? 'After' : 'Before'
            return (
              <li key={id}>
                <a href={publicPhotoUrl(id)} target="_blank" rel="noreferrer" aria-label={`${when} photo of ${issue.category}, opens in a new tab`}>
                  <img src={publicPhotoUrl(id)} alt="" loading="lazy" className="size-20 rounded-lg border border-line object-cover" />
                </a>
                <span className="text-caption text-muted">{when}</span>
              </li>
            )
          })}
        </ul>
      )}
    </div>
  )
}

function Moves({ onMove }: { onMove: (map: LeafletMap) => void }) {
  const map = useMapEvents({ moveend: () => onMove(map) })
  useEffect(() => onMove(map), [map, onMove]) // the starting view
  return null
}

/** The API refuses boxes beyond the globe's edges, which a map zoomed far out goes past. */
function boxOf(map: LeafletMap) {
  const bounds = map.getBounds()
  const clamp = (value: number, limit: number) => Math.max(-limit, Math.min(limit, value))
  return [
    clamp(bounds.getWest(), 180), clamp(bounds.getSouth(), 90), clamp(bounds.getEast(), 180), clamp(bounds.getNorth(), 90),
  ].map((value) => value.toFixed(5)).join(',')
}
