import { api } from './client'

export interface Counts {
  open: number
  overdue: number
  awaiting: number
  verified: number
  /** Closed without enough answers. Never shown as a success. */
  unverified: number
  rejected: number
}

export interface CountedGroup {
  id: number
  name: string
  counts: Counts
}

export interface Summary {
  totals: Counts
  /** 0 to 1, or null while there are too few closed issues. */
  verifiedRate: number | null
  medianHours: number | null
  minimumSample: number
  /** Most open first. */
  categories: CountedGroup[]
  departments: CountedGroup[]
  /** The last twelve, oldest first. */
  weeks: Week[]
}

export interface Week {
  /** A Monday, like 2026-12-28. */
  start: string
  reported: number
  verified: number
  unverified: number
}

/** All departments together, for everyone. */
export interface PublicTotals {
  open: number
  awaiting: number
  verified: number
  unverified: number
  verifiedRate: number | null
}

export async function getPublicTotals(signal?: AbortSignal): Promise<PublicTotals> {
  return (await api.get<PublicTotals>('/public/totals', { signal })).data
}

export async function getSummary(signal?: AbortSignal): Promise<Summary> {
  return (await api.get<Summary>('/analytics/summary', { signal })).data
}
