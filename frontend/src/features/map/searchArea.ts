export interface Area {
  name: string
  /** south, north, west, east */
  box: [number, number, number, number]
}

/**
 * OpenStreetMap's own search. Its rules allow light use without suggestions while typing, so this runs
 * only when someone presses Search. It is a plain fetch: our access token must never go to another site.
 */
export async function searchArea(text: string, signal?: AbortSignal): Promise<Area[]> {
  const params = new URLSearchParams({ q: text, format: 'jsonv2', limit: '5', countrycodes: 'in', viewbox: '78.2,17.6,78.7,17.2' })
  const answer = await fetch(`https://nominatim.openstreetmap.org/search?${params}`, { signal, credentials: 'omit' })
  if (!answer.ok) throw new Error('The search did not answer.')
  const found = (await answer.json()) as { display_name: string; boundingbox: string[] }[]
  return found.map((area) => ({ name: area.display_name, box: area.boundingbox.map(Number) as Area['box'] }))
}
