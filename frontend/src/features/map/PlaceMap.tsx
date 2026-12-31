import 'leaflet/dist/leaflet.css'
import { MapContainer, Marker, TileLayer } from 'react-leaflet'
import { placeZoom, tiles } from './mapConfig'
import { pin } from './pin'

/** Shows one place. The pin cannot be moved. */
export function PlaceMap({ latitude, longitude, label }: { latitude: number; longitude: number; label: string }) {
  return (
    <div className="isolate h-72 overflow-hidden rounded-lg border border-control">
      <MapContainer center={[latitude, longitude]} zoom={placeZoom} scrollWheelZoom={false}
        fadeAnimation={false} zoomAnimation={false} className="size-full">
        <TileLayer {...tiles} />
        <Marker position={[latitude, longitude]} icon={pin} alt={label} interactive={false} />
      </MapContainer>
    </div>
  )
}
