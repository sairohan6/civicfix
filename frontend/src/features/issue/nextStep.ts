import type { ClosureReason, IssueStatus } from '../../api/reports'

/** What a reporter or visitor can expect now. Promises nothing that the server does not do. */
export function nextStep(status: IssueStatus, closureReason: ClosureReason | null): { title: string; text: string } {
  switch (status) {
    case 'REPORTED':
      return { title: 'An admin looks at it', text: 'They check the report, say how serious it is and choose a worker.' }
    case 'UNDER_REVIEW':
      return { title: 'A worker gets the task', text: 'An admin has seen it and chooses who will repair it.' }
    case 'ASSIGNED':
      return { title: 'The work starts', text: 'A worker has the task. The status changes when they begin.' }
    case 'IN_PROGRESS':
      return { title: 'The repair is finished with a photo', text: 'The worker is on it. They can only finish it with a photo of the result.' }
    case 'RESOLVED':
      return {
        title: 'The reporters check the repair',
        text: 'It closes as verified when more than half of them confirm it. One person with a photo can reopen it.',
      }
    case 'REJECTED':
      return { title: 'Nothing more is planned', text: 'An admin decided not to work on it. The reason is in the history.' }
    case 'CLOSED':
      return closureReason === 'CITIZEN_VERIFIED'
        ? { title: 'This one is done', text: 'The people who reported it confirmed the repair. If the problem returns, report it again.' }
        : { title: 'Closed without proof', text: 'Too few reporters answered in time, so this repair does not count as verified. If it is still broken, report it again.' }
  }
}
