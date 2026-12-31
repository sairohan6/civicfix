import { useSyncExternalStore } from 'react'

function subscribe(changed: () => void) {
  addEventListener('online', changed)
  addEventListener('offline', changed)
  return () => {
    removeEventListener('online', changed)
    removeEventListener('offline', changed)
  }
}

/** False when the device knows it has no connection. True does not promise that the server can be reached. */
export const useOnline = () => useSyncExternalStore(subscribe, () => navigator.onLine)
