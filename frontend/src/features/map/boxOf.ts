import type { Map as LeafletMap } from 'leaflet'

/** The visible part. The API refuses boxes beyond the globe's edges, which a map zoomed far out goes past. */
export function boxOf(map: LeafletMap) {
  const bounds = map.getBounds()
  const clamp = (value: number, limit: number) => Math.max(-limit, Math.min(limit, value))
  return [
    clamp(bounds.getWest(), 180), clamp(bounds.getSouth(), 90), clamp(bounds.getEast(), 180), clamp(bounds.getNorth(), 90),
  ].map((value) => value.toFixed(5)).join(',')
}
