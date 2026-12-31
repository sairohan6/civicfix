import type { QueueQuery } from '../../api/admin'

export const views = {
  decide: { label: 'Needs a decision', statuses: 'REPORTED,UNDER_REVIEW' },
  working: { label: 'With a worker', statuses: 'ASSIGNED,IN_PROGRESS' },
  waiting: { label: 'Awaiting confirmation', statuses: 'RESOLVED' },
  finished: { label: 'Closed or rejected', statuses: 'CLOSED,REJECTED' },
  all: { label: 'All', statuses: undefined },
}
export type View = keyof typeof views

export const sorts: Record<string, string> = {
  'priorityScore,desc': 'Highest priority',
  'dueAt,asc': 'Earliest deadline',
  'createdAt,desc': 'Newest',
  'createdAt,asc': 'Oldest',
}

/** The list an admin asked for. It lives in the address, so going back and sharing a link both work. */
export interface QueueChoice {
  view: View
  q: string
  sort: string
  department: string
  category: string
  severity: string
  overdue: boolean
  page: number
}

export function readChoice(params: URLSearchParams): QueueChoice {
  const text = (name: string) => params.get(name) ?? ''
  return {
    view: text('show') in views ? (text('show') as View) : 'decide',
    q: text('q'),
    sort: text('sort') in sorts ? text('sort') : 'priorityScore,desc',
    department: text('department'),
    category: text('category'),
    severity: text('severity'),
    overdue: text('overdue') === 'yes',
    page: Math.max(0, Number(text('page')) || 0),
  }
}

export function toQuery({ view, q, sort, department, category, severity, overdue, page }: QueueChoice): QueueQuery {
  return {
    status: views[view].statuses, q: q || undefined, sort, departmentId: department || undefined, categoryId: category || undefined,
    severity: severity || undefined, overdue: overdue || undefined, page,
  }
}
