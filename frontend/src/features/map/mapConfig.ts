/** Where the map opens before a place is chosen: central Hyderabad. Change it to the pilot's location. */
export const startView = { center: [17.385, 78.4867] as [number, number], zoom: 12 }

/** A neighbourhood. */
export const areaZoom = 15

/** Close enough to tell one side of a road from the other. */
export const placeZoom = 17

export const tiles = {
  url: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
  attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
  maxZoom: 19,
}
