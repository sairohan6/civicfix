import { divIcon } from 'leaflet'
import type { PublicIssue } from '../../api/issues'
import type { IssueStatus } from '../../api/reports'

/** The colour tokens StatusBadge uses. The pin's popup and the list below the map show the label. */
const colours: Record<Exclude<IssueStatus, 'CLOSED'>, string> = {
  REPORTED: 'reported',
  UNDER_REVIEW: 'review',
  ASSIGNED: 'assigned',
  IN_PROGRESS: 'progress',
  RESOLVED: 'resolved',
  REJECTED: 'rejected',
}

export function statusPin({ status, closureReason }: PublicIssue) {
  const colour =
    status !== 'CLOSED' ? colours[status] : closureReason === 'CITIZEN_VERIFIED' ? 'verified' : 'unverified'
  return divIcon({
    className: '',
    iconSize: [44, 44],
    iconAnchor: [22, 40],
    popupAnchor: [0, -34],
    html: `<svg viewBox="0 0 44 44" width="44" height="44" aria-hidden="true">
      <path fill="var(--color-${colour})" stroke="var(--color-surface)" stroke-width="2" d="M22 8c-6.7 0-12 5.2-12 11.7C10 28.3 22 40 22 40s12-11.7 12-20.3C34 13.2 28.7 8 22 8Z"/>
      <circle cx="22" cy="20" r="4" fill="var(--color-surface)"/></svg>`,
  })
}
