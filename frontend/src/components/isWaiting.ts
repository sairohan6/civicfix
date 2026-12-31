import type { IssueStatus } from '../api/reports'

/** Work is still to be done, so the deadline matters. */
export function isWaiting(status: IssueStatus) {
  return status === 'REPORTED' || status === 'UNDER_REVIEW' || status === 'ASSIGNED' || status === 'IN_PROGRESS'
}
