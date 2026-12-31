import { api } from './client'

export interface Counts {
  open: number
  overdue: number
  awaiting: number
  verified: number
  /** Closed without enough answers. Never shown as a success. */
  unverified: number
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
}

export async function getSummary(signal?: AbortSignal): Promise<Summary> {
  return (await api.get<Summary>('/analytics/summary', { signal })).data
}
