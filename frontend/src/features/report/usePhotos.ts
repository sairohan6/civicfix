import { useEffect, useRef, useState } from 'react'
import type { PickedPhoto } from './photos'

/** The chosen photos. Previews hold them in memory, so they are released when the page closes. */
export function usePhotos() {
  const [photos, setPhotos] = useState<PickedPhoto[]>([])
  const current = useRef(photos)
  useEffect(() => {
    current.current = photos
  }, [photos])
  useEffect(() => () => current.current.forEach((photo) => URL.revokeObjectURL(photo.previewUrl)), [])
  return [photos, setPhotos] as const
}
