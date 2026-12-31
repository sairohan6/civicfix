import { divIcon } from 'leaflet'

export const pin = divIcon({
  className: '',
  iconSize: [44, 48],
  iconAnchor: [22, 47],
  html: `<svg viewBox="0 0 32 35" width="44" height="48" aria-hidden="true">
    <path fill="var(--color-primary)" stroke="var(--color-on-primary)" stroke-width="2" d="M16 2C9.4 2 4 7.3 4 13.8 4 22.5 16 34 16 34s12-11.5 12-20.2C28 7.3 22.6 2 16 2Z"/>
    <circle cx="16" cy="14" r="4.5" fill="var(--color-on-primary)"/></svg>`,
})
