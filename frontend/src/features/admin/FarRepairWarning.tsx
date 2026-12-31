import type { RepairLocation } from '../../api/admin'
import { Warning } from './Warning'

const distance = (metres: number) => (metres < 1000 ? `${metres} m` : `${(metres / 1000).toFixed(1)} km`)

/** Location can be wrong, so this asks the admin to look and accuses nobody. */
export function FarRepairWarning({ location }: { location: RepairLocation | null }) {
  if (!location?.far) return null
  return (
    <Warning>
      The repair photos were added about {distance(location.distanceM)} from the issue. A phone’s location can be
      wrong, so compare the photos with the reports.
    </Warning>
  )
}
