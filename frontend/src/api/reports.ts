import { api } from './client'

export type IssueStatus =
  | 'REPORTED' | 'UNDER_REVIEW' | 'ASSIGNED' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED' | 'REJECTED'

export type ClosureReason = 'CITIZEN_VERIFIED' | 'UNVERIFIED' | 'MERGED'

export interface MyReport {
  id: number
  issueId: number
  category: string
  description: string
  status: IssueStatus
  closureReason: ClosureReason | null
  createdAt: string
  photoIds: number[]
}

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export async function getMyReports(signal?: AbortSignal): Promise<Page<MyReport>> {
  return (await api.get<Page<MyReport>>('/reports/mine', { signal })).data
}
