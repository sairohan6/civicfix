import { useCallback, useEffect, useState } from 'react'
import { toProblem } from './problem'

/**
 * Loads when `load` changes (wrap it in useCallback) and on reload(). Earlier data stays visible until
 * the new data arrives.
 */
export function useLoaded<T>(load: (signal: AbortSignal) => Promise<T>) {
  const [data, setData] = useState<T | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const abort = new AbortController()
    load(abort.signal)
      .then((loaded) => {
        if (abort.signal.aborted) return
        setData(loaded)
        setFailure(null)
      })
      .catch((error: unknown) => {
        if (!abort.signal.aborted) setFailure(toProblem(error).message)
      })
    return () => abort.abort()
  }, [load, attempt])

  const reload = useCallback(() => setAttempt((n) => n + 1), [])
  return { data, failure, reload }
}
