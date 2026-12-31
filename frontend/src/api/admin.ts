import { api, type Role } from './client'
import type { ClosureReason, IssueStatus } from './reports'

export type IssueAction = 'REVIEW' | 'REJECT' | 'ASSIGN' | 'MERGE' | 'TRANSFER'

export type PrioritySignal = 'SEVERITY' | 'SAFETY' | 'REPORTERS' | 'AGE'

export interface PriorityView {
  /** 0 to 100. */
  score: number
  /** Why: the points of each signal and the most it can give. */
  parts: { signal: PrioritySignal; points: number; max: number }[]
}

/** How far from the issue the after-photos were added. */
export interface RepairLocation {
  distanceM: number
  accuracyM: number
  far: boolean
}

export interface StaffIssue {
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
  resolutionRound: number
  reopenCount: number
  /** Null once the work is finished. */
  priority: PriorityView | null
}

export interface VoteCount {
  confirmed: number
  /** Different people who may answer. */
  voters: number
  closesAt: string
}

export interface Dispute {
  round: number
  comment: string | null
  createdAt: string
  photoIds: number[]
}

export interface QueueItem {
  issue: StaffIssue
  reporters: number
  worker: string | null
  /** Repaired issues at the same place that this one appeared next to. */
  mayBeFailedFixOf: number[]
  /** For a repaired issue: what came in at its place since. */
  newReportsNearby: number[]
  /** Who was told about the current deadline: 1 the department admin, 2 the super admin. */
  escalationLevel: number | null
  /** Null without a repair, or if the location was not shared. */
  repairLocation: RepairLocation | null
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
  issue: StaffIssue
  /** What the server allows in the current status. */
  actions: IssueAction[]
  worker: string | null
  reporters: number
  reports: { id: number; description: string; createdAt: string; photos: { id: number; approved: boolean }[] }[]
  timeline: TimelineEntry[]
  mergeTargets: MergeTarget[]
  workers: { id: number; fullName: string; activeTasks: number }[]
  /** Of the current repair. */
  afterPhotos: { id: number; approved: boolean }[]
  /** Null unless the issue awaits confirmation. */
  votes: VoteCount | null
  disputes: Dispute[]
  mayBeFailedFixOf: number[]
  newReportsNearby: number[]
  escalations: { level: number; reason: 'OVERDUE' | 'REOPENED'; at: string }[]
  repairLocation: RepairLocation | null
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
  enabled: boolean
  activeTasks: number
}

export interface QueueQuery {
  status?: string
  departmentId?: string
  categoryId?: string
  severity?: string
  overdue?: boolean
  /** An issue number or words from its reports. */
  q?: string
  sort?: string
  page: number
}

export async function getQueue(
  query: QueueQuery, signal?: AbortSignal,
): Promise<QueuePage> {
  return (await api.get<QueuePage>('/issues', { params: query, signal })).data
}

export async function getIssue(id: number, signal?: AbortSignal): Promise<IssueDetails> {
  return (await api.get<IssueDetails>(`/issues/${id}`, { signal })).data
}

export async function getTimeline(id: number, signal?: AbortSignal): Promise<TimelineEntry[]> {
  return (await api.get<TimelineEntry[]>(`/issues/${id}/timeline`, { signal })).data
}

type Seen = Pick<StaffIssue, 'id' | 'version'>

export async function reviewIssue({ id, version }: Seen, severity: number, approvedPhotoIds: number[]) {
  await api.post(`/issues/${id}/review`, { version, severity, approvedPhotoIds })
}

export async function approvePhotos({ id, version }: Seen, approvedPhotoIds: number[]) {
  await api.post(`/issues/${id}/photos`, { version, approvedPhotoIds })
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

export async function transferIssue({ id, version }: Seen, departmentId: number | null, reason: string) {
  await api.post(`/issues/${id}/transfer`, { version, departmentId, reason })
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

export async function setEnabled(email: string, enabled: boolean) {
  await api.post('/admin/users/enabled', { email, enabled })
}
