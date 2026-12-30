import { LocateFixed } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import type { Place } from '../../api/reports'
import { Button } from '../../components/Button'
import { FieldGroup } from '../../components/FieldShell'
import { PinMap } from '../map/PinMap'

const byHand = 'You can still place the pin on the map yourself.'

interface Props {
  place: Place | null
  onChange: (place: Place) => void
  error?: string
}

export function LocationPicker({ place, onChange, error }: Props) {
  const [locating, setLocating] = useState(false)
  const [gpsProblem, setGpsProblem] = useState<string | null>(null)
  const [showPoint, setShowPoint] = useState(0)
  // GPS can take seconds. If the pin was placed meanwhile, the late answer must not move it.
  const request = useRef(0)
  useEffect(() => () => void (request.current += 1), [])

  function locate() {
    if (!window.isSecureContext || !navigator.geolocation) {
      setGpsProblem(`This browser does not share your location here. ${byHand}`)
      return
    }
    const id = ++request.current
    setLocating(true)
    setGpsProblem(null)
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        if (id !== request.current) return
        setLocating(false)
        onChange({ latitude: coords.latitude, longitude: coords.longitude, accuracyM: coords.accuracy })
        setShowPoint((n) => n + 1)
      },
      (reason) => {
        if (id !== request.current) return
        setLocating(false)
        setGpsProblem(
          reason.code === reason.PERMISSION_DENIED
            ? `Location is blocked for this site. ${byHand}`
            : `Your location could not be found. ${byHand}`,
        )
      },
      { enableHighAccuracy: true, timeout: 15_000, maximumAge: 0 },
    )
  }

  function placeByHand(point: { latitude: number; longitude: number }) {
    request.current += 1
    setLocating(false)
    setGpsProblem(null)
    onChange({ ...point, accuracyM: null })
  }

  return (
    <FieldGroup id="location" label="Where is it?" error={error}
      hint="Use your location, or tap the map. Drag the pin to correct it.">
      <Button variant="secondary" className="mt-2 mb-3 w-full sm:w-auto" disabled={locating} onClick={locate}>
        <LocateFixed className="size-5" aria-hidden="true" />
        {locating ? 'Finding your location…' : 'Use my location'}
      </Button>
      <p role="status" className="mb-3 text-caption text-muted">{gpsProblem ?? describePlace(place)}</p>
      <PinMap point={place} showPoint={showPoint} onPlace={placeByHand} />
    </FieldGroup>
  )
}

function describePlace(place: Place | null) {
  if (!place) return 'No location set yet.'
  if (place.accuracyM === null) return 'Location set with the pin.'
  const metres = Math.max(1, Math.round(place.accuracyM)).toLocaleString('en-IN')
  return place.accuracyM > 50
    ? `Location set, but only to within about ${metres} m. Move the pin to the exact spot.`
    : `Location set to within about ${metres} m. Move the pin if the problem is not right here.`
}
