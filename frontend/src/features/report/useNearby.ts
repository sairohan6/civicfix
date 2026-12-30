import { useEffect, useState } from 'react'
import { getNearbyIssues, type NearbyIssue } from '../../api/issues'
import type { Place } from '../../api/reports'

/** An issue id means "the same problem as this one". */
export type Choice = number | 'different' | null

export interface Nearby {
  issues: NearbyIssue[]
  choice: Choice
  choose: (choice: Choice) => void
  /** Shows a newer list, for example from a 409, and asks again. */
  replace: (issues: NearbyIssue[]) => void
  needsChoice: boolean
  answer: { joinIssueId: number | null; seenIssueIds: number[] }
}

/**
 * Looks for open issues of the same category around the pin. If the search fails the report can still
 * be sent, because the server checks again and answers with the list.
 */
export function useNearby(categoryId: string, place: Place | null): Nearby {
  const latitude = place?.latitude
  const longitude = place?.longitude
  // A list and its answer belong to one place and category. After either changes, they no longer count.
  const key = `${categoryId}|${latitude}|${longitude}`
  const [state, setState] = useState<{ key: string; issues: NearbyIssue[]; choice: Choice }>(
    { key: '', issues: [], choice: null },
  )
  const { issues, choice } = state.key === key ? state : { issues: [], choice: null }

  useEffect(() => {
    if (!categoryId || latitude === undefined || longitude === undefined) return
    const abort = new AbortController()
    getNearbyIssues(categoryId, { latitude, longitude }, abort.signal)
      .then((found) => {
        if (!abort.signal.aborted) setState({ key, issues: found, choice: null })
      })
      .catch(() => {})
    return () => abort.abort()
  }, [key, categoryId, latitude, longitude])

  return {
    issues,
    choice,
    choose: (next) => setState({ key, issues, choice: next }),
    replace: (next) => setState({ key, issues: next, choice: null }),
    needsChoice: issues.length > 0 && choice === null,
    answer: {
      joinIssueId: typeof choice === 'number' ? choice : null,
      seenIssueIds: choice === 'different' ? issues.map((issue) => issue.id) : [],
    },
  }
}
