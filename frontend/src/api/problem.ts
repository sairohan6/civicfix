import axios from 'axios'
import type { NearbyIssue } from './issues'

export interface Problem {
  /** The HTTP status, if the server answered. */
  status?: number
  message: string
  fields: Record<string, string>
  /** Sent with a 409 when a report may be a duplicate. */
  candidates?: NearbyIssue[]
}

/** Turns a failed call into text for the user. The backend sends RFC 9457 problem details. */
export function toProblem(error: unknown): Problem {
  if (axios.isAxiosError(error) && error.response) {
    const body = error.response.data as { detail?: string; errors?: Record<string, string>; candidates?: NearbyIssue[] } | undefined
    return {
      status: error.response.status,
      message: body?.detail ?? 'CivicFix could not answer. Try again in a moment.',
      fields: body?.errors ?? {},
      candidates: body?.candidates,
    }
  }
  return { message: 'Could not reach CivicFix. Check your connection and try again.', fields: {} }
}
