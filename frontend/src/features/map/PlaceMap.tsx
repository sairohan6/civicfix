import 'leaflet/dist/leaflet.css'
import { MapContainer, Marker, TileLayer } from 'react-leaflet'
import { placeZoom, tiles } from './mapConfig'
import { pin } from './pin'

/** Shows one place. The pin cannot be moved. */
export function PlaceMap({ latitude, longitude, label, small = false }: { latitude: number; longitude: number; label: string; small?: boolean }) {
  return (
    <div className={`isolate overflow-hidden rounded-lg border border-control ${small ? 'h-44' : 'h-64'}`}>
      <MapContainer center={[latitude, longitude]} zoom={placeZoom} scrollWheelZoom={false}
        fadeAnimation={false} zoomAnimation={false} className="size-full">
        <TileLayer {...tiles} />
        <Marker position={[latitude, longitude]} icon={pin} title={label} keyboard={false} interactive={false} />
      </MapContainer>
    </div>
  )
}
