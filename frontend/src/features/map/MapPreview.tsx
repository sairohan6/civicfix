import type { Map as LeafletMap } from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useState } from 'react'
import { MapContainer, Marker, TileLayer } from 'react-leaflet'
import { getPublicIssues, type PublicIssues } from '../../api/issues'
import { boxOf } from './boxOf'
import { groupPin } from './groupPin'
import { IssuePins } from './IssuePins'
import { startView, tiles } from './mapConfig'

/** The real map with today's issues, only to look at. The link beside it opens the map to use. */
export function MapPreview() {
  const [map, setMap] = useState<LeafletMap | null>(null)
  const [found, setFound] = useState<PublicIssues | null>(null)

  useEffect(() => {
    if (!map) return
    const abort = new AbortController()
    getPublicIssues({ bbox: boxOf(map) }, abort.signal).then(setFound).catch(() => {}) // Then it is just a map.
    return () => abort.abort()
  }, [map])

  return (
    <div inert className="isolate size-full">
      <MapContainer ref={setMap} center={startView.center} zoom={startView.zoom - 1} zoomControl={false} dragging={false}
        scrollWheelZoom={false} doubleClickZoom={false} touchZoom={false} boxZoom={false} keyboard={false}
        fadeAnimation={false} zoomAnimation={false} className="size-full">
        <TileLayer {...tiles} detectRetina />
        {found?.groups.map((group) => (
          <Marker key={`${group.latitude},${group.longitude}`} position={[group.latitude, group.longitude]} icon={groupPin(group.count)} />
        ))}
        {found?.groups.length === 0 && <IssuePins issues={found.items} />}
      </MapContainer>
    </div>
  )
}
