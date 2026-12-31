import type { Map as LeafletMap } from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { LocateFixed } from 'lucide-react'
import { useCallback, useEffect, useState } from 'react'
import { MapContainer, Marker, Popup, TileLayer, useMapEvents, ZoomControl } from 'react-leaflet'
import { Link, useSearchParams } from 'react-router'
import { getPublicIssues, type PublicIssue, type PublicIssues } from '../../api/issues'
import { toProblem } from '../../api/problem'
import { getCategories } from '../../api/reports'
import { useLoaded } from '../../api/useLoaded'
import { Button } from '../../components/Button'
import { CategoryMark } from '../../components/CategoryMark'
import { EmptyState, LoadFailure } from '../../components/EmptyState'
import { currentPlace } from '../../components/currentPlace'
import { count, formatDate } from '../../components/formatDate'
import { Select } from '../../components/Input'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'
import { StatusBadge } from '../../components/StatusBadge'
import { useToast } from '../../components/toast'
import { AreaSearch } from './AreaSearch'
import { boxOf } from './boxOf'
import { groupPin } from './groupPin'
import { IssuePins } from './IssuePins'
import { areaZoom, placeZoom, startView, tiles } from './mapConfig'

const statusFilters = {
  open: { label: 'Not finished', statuses: 'REPORTED,UNDER_REVIEW,ASSIGNED,IN_PROGRESS,RESOLVED' },
  closed: { label: 'Closed', statuses: 'CLOSED' },
  all: { label: 'All', statuses: undefined },
}
type StatusFilter = keyof typeof statusFilters

const listLimit = 30

export function MapPage() {
  const [map, setMap] = useState<LeafletMap | null>(null)
  const [bbox, setBbox] = useState<string | null>(null)
  const { data: categories } = useLoaded(getCategories) // The map works without this filter.
  // In the address, so that coming back from an issue shows the same choice.
  const [params, setParams] = useSearchParams()
  const category = params.get('category') ?? ''
  const show = params.get('show') ?? ''
  const status: StatusFilter = show in statusFilters ? (show as StatusFilter) : 'open'
  const [found, setFound] = useState<PublicIssues | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [selected, setSelected] = useState<PublicIssue | null>(null)
  const [locating, setLocating] = useState(false)
  const showToast = useToast()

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

  function change(name: string, value: string) {
    const next = new URLSearchParams(params)
    if (value) next.set(name, value)
    else next.delete(name)
    setParams(next, { replace: true })
    setSelected(null)
  }

  async function showMyArea() {
    setLocating(true)
    const place = await currentPlace()
    setLocating(false)
    if (place) map?.setView([place.latitude, place.longitude], areaZoom, { animate: false })
    else showToast('Your location could not be found. Move the map by hand.', 'error')
  }

  function open(issue: PublicIssue) {
    // The map keeps its place, so the list does not change under the person's finger.
    map?.getContainer().scrollIntoView({ block: 'nearest' })
    setSelected(issue)
  }

  return (
    <div className="lg:grid lg:h-[calc(100dvh-var(--header,0px))] lg:grid-cols-[25rem_minmax(0,1fr)] lg:grid-rows-[auto_minmax(0,1fr)]">
      <div className="px-5 pt-6 pb-4 lg:border-r lg:border-b lg:border-line lg:bg-surface">
        <PageHeader title="Problem map" />
        <div className="mt-4 space-y-3">
          <AreaSearch onChoose={({ box: [south, north, west, east] }) =>
            map?.fitBounds([[south, west], [north, east]], { animate: false, maxZoom: placeZoom })} />
          <div className="grid grid-cols-2 gap-3">
            <Select label="Category" value={category} onChange={(event) => change('category', event.target.value)}>
              <option value="">All</option>
              {categories?.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
            </Select>
            <Select label="Status" value={status} onChange={(event) => change('show', event.target.value)}>
              {Object.entries(statusFilters).map(([key, { label }]) => <option key={key} value={key}>{label}</option>)}
            </Select>
          </div>
        </div>
      </div>

      <div className="relative isolate h-[60dvh] min-h-80 border-y border-line lg:col-start-2 lg:row-span-2 lg:row-start-1 lg:h-full lg:border-0">
        <MapContainer ref={setMap} center={startView.center} zoom={startView.zoom} fadeAnimation={false} zoomAnimation={false}
          zoomControl={false} className="size-full">
          <TileLayer {...tiles} />
          {/* The default corner, top left, would cover popups on a phone. */}
          <ZoomControl position="bottomright" />
          <Moves onMove={onMove} />
          {found?.groups.map((group) => {
            const label = `${count(group.count, 'problem', 'problems')} here. Zoom in.`
            return (
              <Marker key={`${group.latitude},${group.longitude}`} position={[group.latitude, group.longitude]} icon={groupPin(group.count)}
                title={label} alt={label}
                eventHandlers={{ click: () => map?.setView([group.latitude, group.longitude], map.getZoom() + 2, { animate: false }) }} />
            )
          })}
          {found?.groups.length === 0 && <IssuePins issues={found.items} onSelect={setSelected} />}
          {selected && (
            <Popup key={selected.id} position={[selected.latitude, selected.longitude]} offset={[0, -30]}
              eventHandlers={{ remove: () => setSelected((now) => (now?.id === selected.id ? null : now)) }}>
              <Facts issue={selected} />
              <Link to={`/issues/${selected.id}`} className="mt-2 inline-flex min-h-11 items-center font-sans text-body font-semibold underline">
                <span className="text-primary">Open issue #{selected.id}</span>
              </Link>
            </Popup>
          )}
        </MapContainer>
        <Button variant="secondary" className="absolute top-3 right-3 z-1000 px-4 shadow-float" disabled={!map || locating} onClick={() => void showMyArea()}>
          <LocateFixed className="size-5" aria-hidden="true" />{locating ? 'Finding you…' : 'Near me'}
        </Button>
      </div>

      <section aria-label="Problems in this area" tabIndex={-1} className="px-5 py-5 lg:overflow-y-auto lg:border-r lg:border-line lg:bg-surface lg:px-0 lg:py-0">
        {failure ? <div className="lg:p-5"><LoadFailure title="The problems did not load" message={failure} onRetry={() => setAttempt((n) => n + 1)} /></div>
          : found ? <Results found={found} selected={selected} onOpen={open} />
          : <div className="lg:p-5"><CardListSkeleton label="Loading problems" /></div>}
      </section>
    </div>
  )
}

function Results({ found: { total, items, groups }, selected, onOpen }: {
  found: PublicIssues
  selected: PublicIssue | null
  onOpen: (issue: PublicIssue) => void
}) {
  if (items.length === 0) {
    return (
      <div className="lg:p-5">
        <EmptyState title="Nothing to show here">
          <p>No problem in this part of the map matches the filters. Move the map, zoom out or change the filters.</p>
        </EmptyState>
      </div>
    )
  }
  return (
    <>
      <p role="status" className="mb-3 text-caption text-muted lg:m-0 lg:border-b lg:border-line lg:px-5 lg:py-3">
        {count(total, 'problem', 'problems')} in this area.
        {groups.length > 0 && ' The numbers on the map show where. Zoom in to see them one by one.'}
        {total > listLimit && ` The newest ${Math.min(listLimit, items.length)} are listed.`}
      </p>
      <ul className="divide-y divide-line overflow-hidden rounded-xl border border-line bg-surface lg:rounded-none lg:border-0 lg:border-b">
        {items.slice(0, listLimit).map((issue) => (
          <li key={issue.id}>
            <button type="button" aria-pressed={selected?.id === issue.id} onClick={() => onOpen(issue)}
              className="flex w-full items-center gap-4 px-4 py-3 text-left -outline-offset-3 hover:bg-canvas aria-pressed:bg-primary-tint lg:px-5">
              <CategoryMark name={issue.category} />
              <Facts issue={issue} />
            </button>
          </li>
        ))}
      </ul>
      <p className="mt-3 text-caption text-muted lg:px-5 lg:pb-5">Places are approximate. Names and descriptions are never shown here.</p>
    </>
  )
}

/** Used in both places, so that a pin's colour always comes with its label. */
function Facts({ issue }: { issue: PublicIssue }) {
  return (
    <span className="block min-w-0 font-sans text-body text-ink">
      <span className="block font-semibold">{issue.category}</span>
      <span className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1">
        <StatusBadge status={issue.status} closureReason={issue.closureReason} />
        <span className="text-caption text-muted">{formatDate(issue.reportedAt)}</span>
      </span>
    </span>
  )
}

function Moves({ onMove }: { onMove: (map: LeafletMap) => void }) {
  const map = useMapEvents({ moveend: () => onMove(map), resize: () => onMove(map) })
  useEffect(() => onMove(map), [map, onMove]) // the starting view
  return null
}
