import { api, type Role } from './client'
import type { ClosureReason, IssueStatus } from './reports'

export type IssueAction = 'REVIEW' | 'REJECT' | 'ASSIGN' | 'MERGE'

export interface AdminIssue {
  id: number
  /** Sent back with every action, so that acting on an outdated screen is refused. */
  version: number
  category: string
  departmentId: number
  status: IssueStatus
  closureReason: ClosureReason | null
  severity: number
  latitude: number
  longitude: number
  createdAt: string
  dueAt: string
  overdue: boolean
  mergedIntoId: number | null
}

export interface QueueItem {
  issue: AdminIssue
  reporters: number
  worker: string | null
}

export interface QueuePage {
  items: QueueItem[]
  page: number
  totalItems: number
  totalPages: number
}

export interface MergeTarget {
  id: number
  category: string
  status: IssueStatus
  distanceM: number
  createdAt: string
  reporters: number
}

export interface TimelineEntry {
  from: IssueStatus | null
  to: IssueStatus
  note: string | null
  at: string
}

export interface IssueDetails {
  issue: AdminIssue
  /** What the server allows in the current status. */
  actions: IssueAction[]
  worker: string | null
  reporters: number
  reports: { id: number; description: string; createdAt: string; photos: { id: number; approved: boolean }[] }[]
  timeline: TimelineEntry[]
  mergeTargets: MergeTarget[]
  workers: { id: number; fullName: string; activeTasks: number }[]
}

export interface Department {
  id: number
  name: string
}

export interface StaffMember {
  id: number
  fullName: string
  email: string
  role: Role
  departmentId: number | null
  activeTasks: number
}

export async function getQueue(
  query: { status?: string; departmentId?: string; page: number }, signal?: AbortSignal,
): Promise<QueuePage> {
  return (await api.get<QueuePage>('/issues', { params: query, signal })).data
}

export async function getIssue(id: number, signal?: AbortSignal): Promise<IssueDetails> {
  return (await api.get<IssueDetails>(`/issues/${id}`, { signal })).data
}

export async function getTimeline(id: number, signal?: AbortSignal): Promise<TimelineEntry[]> {
  return (await api.get<TimelineEntry[]>(`/issues/${id}/timeline`, { signal })).data
}

type Seen = Pick<AdminIssue, 'id' | 'version'>

export async function reviewIssue({ id, version }: Seen, severity: number, approvedPhotoIds: number[]) {
  await api.post(`/issues/${id}/review`, { version, severity, approvedPhotoIds })
}

export async function rejectIssue({ id, version }: Seen, reason: string) {
  await api.post(`/issues/${id}/reject`, { version, reason })
}

export async function mergeIssue({ id, version }: Seen, targetIssueId: number | null) {
  await api.post(`/issues/${id}/merge`, { version, targetIssueId })
}

export async function assignIssue({ id, version }: Seen, workerId: number | null) {
  await api.post(`/issues/${id}/assign`, { version, workerId })
}

export async function getDepartments(signal?: AbortSignal): Promise<Department[]> {
  return (await api.get<Department[]>('/admin/departments', { signal })).data
}

export async function getStaff(signal?: AbortSignal): Promise<StaffMember[]> {
  return (await api.get<StaffMember[]>('/admin/users', { signal })).data
}

export async function setRole(email: string, role: Role, departmentId: number | null) {
  await api.post('/admin/users/role', { email, role, departmentId })
}
