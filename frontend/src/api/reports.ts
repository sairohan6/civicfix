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
  latitude: number
  longitude: number
  photoIds: number[]
}

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface Category {
  id: number
  name: string
}

export interface Place {
  latitude: number
  longitude: number
  /** Null when a person placed the pin, because then there is no GPS reading to describe. */
  accuracyM: number | null
}

export interface NewReport {
  categoryId: string
  description: string
  place: Place
  photos: File[]
  /** The nearby issue this report is about, or null for a new problem. */
  joinIssueId: number | null
  /** Nearby issues the citizen was shown and said are different. */
  seenIssueIds: number[]
}

export async function getCategories(signal?: AbortSignal): Promise<Category[]> {
  return (await api.get<Category[]>('/categories', { signal })).data
}

export async function getMyReports(page: number, signal?: AbortSignal): Promise<Page<MyReport>> {
  return (await api.get<Page<MyReport>>('/reports/mine', { params: { page, size: 10 }, signal })).data
}

/** The caller's own reports of one issue. */
export async function getMyReportsOf(issueId: number, signal?: AbortSignal): Promise<MyReport[]> {
  return (await api.get<MyReport[]>(`/reports/mine/${issueId}`, { signal })).data
}

/** Photos need the access token, which an <img> tag cannot send. */
export async function getPhoto(id: number, signal?: AbortSignal): Promise<Blob> {
  return (await api.get<Blob>(`/images/${id}`, { responseType: 'blob', signal })).data
}

/** Sending the same key again returns the first result, so a retry never creates a second report. */
export async function submitReport(report: NewReport, idempotencyKey: string): Promise<void> {
  const form = new FormData()
  form.set('categoryId', report.categoryId)
  form.set('description', report.description)
  form.set('latitude', String(report.place.latitude))
  form.set('longitude', String(report.place.longitude))
  if (report.place.accuracyM !== null) form.set('gpsAccuracyM', String(report.place.accuracyM))
  for (const photo of report.photos) form.append('photos', photo)
  if (report.joinIssueId !== null) form.set('joinIssueId', String(report.joinIssueId))
  for (const id of report.seenIssueIds) form.append('seenIssueIds', String(id))
  await api.post('/reports', form, { headers: { 'Idempotency-Key': idempotencyKey } })
}
