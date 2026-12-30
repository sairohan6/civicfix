import axios from 'axios'

export interface Problem {
  message: string
  fields: Record<string, string>
}

/** Turns a failed call into text for the user. The backend sends RFC 9457 problem details. */
export function toProblem(error: unknown): Problem {
  if (axios.isAxiosError(error) && error.response) {
    const body = error.response.data as { detail?: string; errors?: Record<string, string> } | undefined
    if (body?.detail) return { message: body.detail, fields: body.errors ?? {} }
  }
  return { message: 'Could not reach CivicFix. Check your connection and try again.', fields: {} }
}
