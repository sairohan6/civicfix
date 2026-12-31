import { useSyncExternalStore } from 'react'

// The same width at which the sidebar appears.
const query = typeof matchMedia === 'function' ? matchMedia('(min-width: 64rem)') : null

export const useWide = () =>
  useSyncExternalStore(
    (changed) => {
      query?.addEventListener('change', changed)
      return () => query?.removeEventListener('change', changed)
    },
    () => query?.matches ?? false,
  )
