import type { Dispute, StaffIssue } from './admin'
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

export async function resolveTask({ id, version }: StaffIssue, photos: File[]) {
  const form = new FormData()
  form.set('version', String(version))
  for (const photo of photos) form.append('photos', photo)
  await api.post(`/issues/${id}/resolve`, form)
}
