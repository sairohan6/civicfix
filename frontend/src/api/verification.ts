import type { VoteCount } from './admin'
import { api } from './client'

/** A repair that waits for the people who reported the problem. */
export interface FixToJudge {
  /** Which attempt this is. Sent back, so that an old screen cannot judge a newer repair. */
  round: number
  afterPhotoIds: number[]
  myAnswer: boolean | null
  mayAnswer: boolean
  votes: VoteCount
}

export async function getFix(issueId: number, signal?: AbortSignal): Promise<FixToJudge> {
  return (await api.get<FixToJudge>(`/issues/${issueId}/verification`, { signal })).data
}

export async function confirmFix(issueId: number, round: number) {
  const form = new FormData()
  form.set('round', String(round))
  form.set('confirmed', 'true')
  await api.post(`/issues/${issueId}/verification`, form)
}

export async function disputeFix(issueId: number, round: number, comment: string, photos: File[]) {
  const form = new FormData()
  form.set('round', String(round))
  form.set('confirmed', 'false')
  form.set('comment', comment)
  for (const photo of photos) form.append('photos', photo)
  await api.post(`/issues/${issueId}/verification`, form)
}
