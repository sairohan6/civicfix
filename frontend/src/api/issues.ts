import { api } from './client'
import type { ClosureReason, IssueStatus } from './reports'

/** An open issue that a new report may be about. */
export interface NearbyIssue {
  id: number
  categoryId: number
  category: string
  status: IssueStatus
  distanceM: number
  reportedAt: string
  reporters: number
  reportedByMe: boolean
}

/** Only `sameCategory` needs an answer before sending. */
export interface NearbyGroups {
  sameCategory: NearbyIssue[]
  otherCategories: NearbyIssue[]
}

export interface PublicIssue {
  id: number
  category: string
  status: IssueStatus
  closureReason: ClosureReason | null
  latitude: number
  longitude: number
  reportedAt: string
  /** Only photos that an admin approved. */
  photos: { id: number; afterRepair: boolean }[]
}

export interface PublicIssues {
  items: PublicIssue[]
  truncated: boolean
}

export interface MapQuery {
  /** west,south,east,north */
  bbox: string
  category?: string
  status?: string
}

export async function getNearbyIssues(
  categoryId: string, place: { latitude: number; longitude: number }, signal?: AbortSignal,
): Promise<NearbyGroups> {
  const params = { categoryId, lat: place.latitude, lng: place.longitude }
  return (await api.get<NearbyGroups>('/issues/nearby', { params, signal })).data
}

export const publicPhotoUrl = (id: number) => `/api/v1/public/photos/${id}`

export async function getPublicIssues(query: MapQuery, signal?: AbortSignal): Promise<PublicIssues> {
  return (await api.get<PublicIssues>('/public/issues', { params: query, signal })).data
}
