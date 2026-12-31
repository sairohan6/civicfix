export interface Place {
  latitude: number
  longitude: number
  accuracyM: number
}

const waitMs = 10_000

/**
 * Where the device is, or null if that is blocked, unavailable or slow. A worker can always finish
 * without it. The extra timer covers a permission question that nobody answers.
 */
export function currentPlace(): Promise<Place | null> {
  return new Promise((resolve) => {
    if (!navigator.geolocation) return resolve(null)
    setTimeout(() => resolve(null), waitMs)
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => resolve({ latitude: coords.latitude, longitude: coords.longitude, accuracyM: coords.accuracy }),
      () => resolve(null),
      { enableHighAccuracy: true, timeout: waitMs, maximumAge: 0 },
    )
  })
}
