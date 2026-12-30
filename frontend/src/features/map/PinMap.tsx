import { divIcon, type Map as LeafletMap } from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef, useState } from 'react'
import { MapContainer, Marker, TileLayer, useMapEvents } from 'react-leaflet'
import { Button } from '../../components/Button'
import { placeZoom, startView, tiles } from './mapConfig'

export interface Point {
  latitude: number
  longitude: number
}

const pin = divIcon({
  className: '',
  iconSize: [44, 48],
  iconAnchor: [22, 47],
  html: `<svg viewBox="0 0 32 35" width="44" height="48" aria-hidden="true">
    <path fill="var(--color-primary)" stroke="var(--color-on-primary)" stroke-width="2" d="M16 2C9.4 2 4 7.3 4 13.8 4 22.5 16 34 16 34s12-11.5 12-20.2C28 7.3 22.6 2 16 2Z"/>
    <circle cx="16" cy="14" r="4.5" fill="var(--color-on-primary)"/></svg>`,
})

interface Props {
  point: Point | null
  /** Changes when the map should move to the point, for example after a GPS reading. */
  showPoint: number
  onPlace: (point: Point) => void
}

/** Tap to place the pin, drag to move it. The button does the same for keyboard users. */
export function PinMap({ point, showPoint, onPlace }: Props) {
  const [map, setMap] = useState<LeafletMap | null>(null)
  const latest = useRef(point)
  useEffect(() => {
    latest.current = point
  }, [point])

  useEffect(() => {
    const target = latest.current
    if (map && target && showPoint > 0) {
      map.setView([target.latitude, target.longitude], placeZoom, { animate: false })
    }
  }, [map, showPoint])

  const place = ({ lat, lng }: { lat: number; lng: number }) => onPlace(toPoint(lat, lng))

  return (
    <div>
      {/* "isolate" keeps Leaflet's high z-indexes below the bottom navigation. */}
      <div className="isolate h-72 overflow-hidden rounded-lg border border-control sm:h-88">
        <MapContainer ref={setMap} center={startView.center} zoom={startView.zoom} scrollWheelZoom={false}
          fadeAnimation={false} zoomAnimation={false} className="size-full">
          <TileLayer {...tiles} />
          <Clicks onClick={place} />
          {point && (
            <Marker position={[point.latitude, point.longitude]} icon={pin} draggable alt="Location of the problem"
              eventHandlers={{ dragend: (event) => place(event.target.getLatLng()) }} />
          )}
        </MapContainer>
      </div>
      <Button variant="secondary" className="mt-3 w-full sm:w-auto" disabled={!map}
        onClick={() => map && place(map.getCenter())}>
        Put pin at map centre
      </Button>
    </div>
  )
}

function Clicks({ onClick }: { onClick: (point: { lat: number; lng: number }) => void }) {
  useMapEvents({ click: (event) => onClick(event.latlng) })
  return null
}

/** Six decimals is about 10 cm. Panning past the date line gives longitudes beyond 180, so wrap them. */
function toPoint(lat: number, lng: number): Point {
  const wrapped = ((((lng + 180) % 360) + 360) % 360) - 180
  return { latitude: Number(lat.toFixed(6)), longitude: Number(wrapped.toFixed(6)) }
}
