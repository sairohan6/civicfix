import { useEffect, useState, type RefObject } from 'react'
import { publicPhotoUrl } from './issues'
import { getPhoto } from './reports'

/** A photo that everyone may see has an address. A private one needs the access token. */
export interface PhotoSource {
  id: number
  isPublic?: boolean
}

/** Loads a private photo only when the element is about to scroll into view. */
export function usePhoto({ id, isPublic }: PhotoSource, element: RefObject<HTMLElement | null>) {
  const [loaded, setLoaded] = useState<{ id: number; url: string | null } | null>(null)

  useEffect(() => {
    if (isPublic) return
    const abort = new AbortController()
    let objectUrl: string | null = null
    const load = () =>
      getPhoto(id, abort.signal)
        .then((blob) => {
          if (abort.signal.aborted) return
          objectUrl = URL.createObjectURL(blob)
          setLoaded({ id, url: objectUrl })
        })
        .catch(() => {
          if (!abort.signal.aborted) setLoaded({ id, url: null })
        })
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        observer.disconnect()
        void load()
      }
    }, { rootMargin: '200px' })
    if (element.current) observer.observe(element.current)
    return () => {
      observer.disconnect()
      abort.abort()
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [id, isPublic, element])

  if (isPublic) return { url: publicPhotoUrl(id), failed: false }
  const current = loaded?.id === id ? loaded : null
  return { url: current?.url ?? null, failed: current !== null && current.url === null }
}
