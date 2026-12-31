import Supercluster from 'supercluster'
import { useMemo, useState } from 'react'
import { Marker, useMapEvents } from 'react-leaflet'
import type { PublicIssue } from '../../api/issues'
import { count } from '../../components/formatDate'
import { groupPin } from './groupPin'
import { statusPin } from './statusPin'

/** Pins closer than this many pixels become one number. */
const radius = 50
const lastZoom = 18

/** Every issue as a pin. Pins that would cover each other become one number that opens on a click. */
export function IssuePins({ issues, onSelect }: { issues: PublicIssue[]; onSelect?: (issue: PublicIssue) => void }) {
  const map = useMapEvents({ zoomend: () => setZoom(map.getZoom()) })
  const [zoom, setZoom] = useState(() => map.getZoom())
  const index = useMemo(() => {
    const clusters = new Supercluster<{ issue: PublicIssue }>({ radius, extent: 256, maxZoom: lastZoom })
    return clusters.load(issues.map((issue) => ({
      type: 'Feature', properties: { issue }, geometry: { type: 'Point', coordinates: [issue.longitude, issue.latitude] },
    })))
  }, [issues])
  const shown = useMemo(() => index.getClusters([-180, -85, 180, 85], Math.round(zoom)), [index, zoom])

  return shown.map(({ properties, geometry }) => {
    const [longitude, latitude] = geometry.coordinates
    if ('cluster' in properties) {
      const { cluster_id: id, point_count: size } = properties
      const label = `${count(size, 'problem', 'problems')} here. Zoom in.`
      return (
        <Marker key={`group-${id}`} position={[latitude, longitude]} icon={groupPin(size)} title={label} alt={label} interactive={Boolean(onSelect)}
          eventHandlers={{ click: () => map.setView([latitude, longitude], index.getClusterExpansionZoom(id), { animate: false }) }} />
      )
    }
    const { issue } = properties
    return (
      <Marker key={issue.id} position={[latitude, longitude]} icon={statusPin(issue)} title={`${issue.category} #${issue.id}`}
        interactive={Boolean(onSelect)} eventHandlers={{ click: () => onSelect?.(issue) }} />
    )
  })
}
