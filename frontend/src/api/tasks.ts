import type { Dispute, StaffIssue } from './admin'
import type { Place } from '../components/currentPlace'
import { api } from './client'

export interface TaskDetails {
  issue: StaffIssue
  reports: { id: number; description: string; createdAt: string; photoIds: number[] }[]
  /** Newest first: why earlier repairs were not accepted. */
  disputes: Dispute[]
}

export async function getTasks(signal?: AbortSignal): Promise<StaffIssue[]> {
  return (await api.get<StaffIssue[]>('/worker/tasks', { signal })).data
}

export async function getTask(id: number, signal?: AbortSignal): Promise<TaskDetails> {
  return (await api.get<TaskDetails>(`/worker/tasks/${id}`, { signal })).data
}

export async function startTask({ id, version }: StaffIssue) {
  await api.post(`/issues/${id}/start`, { version })
}

export async function resolveTask({ id, version }: StaffIssue, photos: File[], place: Place | null) {
  const form = new FormData()
  form.set('version', String(version))
  for (const photo of photos) form.append('photos', photo)
  if (place) {
    form.set('latitude', String(place.latitude))
    form.set('longitude', String(place.longitude))
    form.set('accuracyM', String(place.accuracyM))
  }
  await api.post(`/issues/${id}/resolve`, form)
}
