import { divIcon } from 'leaflet'
import type { MapGroup } from '../../api/issues'

/** A number for a part of the map with too many issues to show one by one. */
export function groupPin({ count }: MapGroup) {
  const text = count < 1000 ? String(count) : `${(count / 1000).toFixed(count < 10_000 ? 1 : 0)}k`
  return divIcon({
    className: '',
    iconSize: [48, 48],
    iconAnchor: [24, 24],
    html: `<span class="grid size-12 place-items-center rounded-full border-2 border-surface bg-primary text-caption font-semibold text-on-primary shadow-float">${text}</span>`,
  })
}
